//! Web Push (RFC 8030) z VAPID (RFC 8292) i szyfrowaniem ładunku
//! aes128gcm (RFC 8291). Bez zewnętrznej usługi: backend podpisuje JWT
//! kluczem z env i szyfruje treść kluczem subskrypcji przeglądarki,
//! więc push service widzi tylko szyfrogram.
//!
//! Konfiguracja (env, nigdy w repo): VAPID_PUBLIC_KEY / VAPID_PRIVATE_KEY
//! (base64url; publiczny = punkt P-256 65 B, prywatny = skalar 32 B),
//! VAPID_SUBJECT (mailto:). Generowanie: `node scripts/generate-vapid.mjs`.

use crate::state::AppState;
use aes_gcm::aead::{Aead, KeyInit};
use aes_gcm::{Aes128Gcm, Key, Nonce};
use base64::Engine;
use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use hkdf::Hkdf;
use p256::ecdsa::{Signature, SigningKey, signature::Signer};
use p256::{PublicKey, SecretKey};
use serde_json::json;
use sha2_010::Sha256;
use uuid::Uuid;

pub fn b64url_encode(bytes: &[u8]) -> String {
    URL_SAFE_NO_PAD.encode(bytes)
}

pub fn b64url_decode(raw: &str) -> Option<Vec<u8>> {
    URL_SAFE_NO_PAD
        .decode(raw.trim().trim_end_matches('='))
        .ok()
}

pub fn configured(state: &AppState) -> bool {
    vapid_keys(state).is_some()
}

/// Klucze VAPID z env po walidacji kształtu (bez ujawniania wartości).
fn vapid_keys(state: &AppState) -> Option<(String, Vec<u8>)> {
    let public = state.config.vapid_public_key.as_deref()?.trim();
    let private = state.config.vapid_private_key.as_deref()?.trim();
    let public_bytes = b64url_decode(public)?;
    let private_bytes = b64url_decode(private)?;
    if public_bytes.len() != 65 || public_bytes.first() != Some(&0x04) {
        return None;
    }
    if private_bytes.len() != 32 {
        return None;
    }
    // Publiczny klucz zwracamy w kanonicznej postaci base64url bez paddingu.
    Some((b64url_encode(&public_bytes), private_bytes))
}

pub fn public_key(state: &AppState) -> Option<String> {
    vapid_keys(state).map(|(public, _)| public)
}

#[derive(Debug, Clone)]
pub struct Subscription {
    pub id: Uuid,
    pub endpoint: String,
    pub p256dh: String,
    pub auth: String,
}

#[derive(Debug, Default, Clone)]
pub struct WebPushStats {
    pub devices: i64,
    pub accepted: i64,
    pub failed: bool,
    pub error: Option<String>,
}

/// Wysyła powiadomienie na subskrypcje przeglądarkowe jednego konta
/// (personalnie, jak FCM). Martwe subskrypcje (404/410) są usuwane.
pub async fn push_user_web(
    state: &AppState,
    user_id: Uuid,
    title: &str,
    body: &str,
    kind: &str,
    deep_link: Option<&str>,
) -> WebPushStats {
    let subscriptions: Vec<Subscription> = match load_subscriptions(state, user_id).await {
        Ok(rows) => rows,
        Err(err) => {
            tracing::warn!(error = %err, "nie udało się wczytać subskrypcji Web Push");
            return WebPushStats {
                failed: true,
                error: Some("WEB_PUSH_DB".into()),
                ..Default::default()
            };
        }
    };
    let devices = i64::try_from(subscriptions.len()).unwrap_or(i64::MAX);
    if subscriptions.is_empty() {
        return WebPushStats {
            devices,
            ..Default::default()
        };
    }
    let Some((public_key, private_key)) = vapid_keys(state) else {
        return WebPushStats {
            devices,
            error: Some("WEB_PUSH_NOT_CONFIGURED".into()),
            ..Default::default()
        };
    };
    let payload = json!({
        "title": title,
        "body": body,
        "kind": kind,
        "deep_link": deep_link.unwrap_or("/notifications"),
    })
    .to_string();
    let mut stats = WebPushStats {
        devices,
        ..Default::default()
    };
    for subscription in subscriptions {
        match send_one(
            state,
            &public_key,
            &private_key,
            &subscription,
            payload.as_bytes(),
            kind,
        )
        .await
        {
            Ok(()) => stats.accepted += 1,
            Err(SendError::Gone) => {
                let _ = dbq!(
                    execute,
                    pool & state.pool,
                    "delete from web_push_subscriptions where id = $1",
                    subscription.id
                );
                stats.failed = true;
                stats.error = Some("WEB_PUSH_GONE".into());
            }
            Err(SendError::Other(code)) => {
                stats.failed = true;
                stats.error = Some(code);
            }
        }
    }
    if stats.accepted > 0 {
        stats.error = None;
    }
    stats
}

async fn load_subscriptions(
    state: &AppState,
    user_id: Uuid,
) -> Result<Vec<Subscription>, crate::error::AppError> {
    #[derive(sqlx::FromRow)]
    struct Row {
        id: Uuid,
        endpoint: String,
        p256dh: String,
        auth: String,
    }
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        Row,
        "select id, endpoint, p256dh, auth from web_push_subscriptions where user_id = $1",
        user_id
    )?;
    Ok(rows
        .into_iter()
        .map(|row| Subscription {
            id: row.id,
            endpoint: row.endpoint,
            p256dh: row.p256dh,
            auth: row.auth,
        })
        .collect())
}

enum SendError {
    Gone,
    Other(String),
}

async fn send_one(
    state: &AppState,
    public_key: &str,
    private_key: &[u8],
    subscription: &Subscription,
    payload: &[u8],
    kind: &str,
) -> Result<(), SendError> {
    let receiver_public = b64url_decode(&subscription.p256dh)
        .ok_or_else(|| SendError::Other("WEB_PUSH_BAD_KEY".into()))?;
    let auth_secret = b64url_decode(&subscription.auth)
        .ok_or_else(|| SendError::Other("WEB_PUSH_BAD_KEY".into()))?;
    let (sender_secret, sender_public) = ephemeral_keypair();
    let salt = random_bytes::<16>();
    let ciphertext = encrypt_payload(
        &sender_secret,
        &sender_public,
        &receiver_public,
        &auth_secret,
        &salt,
        payload,
    )
    .ok_or_else(|| SendError::Other("WEB_PUSH_ENCRYPT".into()))?;
    let audience = endpoint_origin(&subscription.endpoint)
        .ok_or_else(|| SendError::Other("WEB_PUSH_BAD_ENDPOINT".into()))?;
    let jwt = vapid_jwt(
        private_key,
        &audience,
        &state.config.vapid_subject,
        chrono::Utc::now().timestamp() + 12 * 3600,
    )
    .ok_or_else(|| SendError::Other("WEB_PUSH_VAPID".into()))?;
    // Topic: maks. 32 znaki url-safe; rodzaj powiadomienia wystarcza,
    // nowsze zastępuje starsze tego samego rodzaju w kolejce push service.
    let topic: String = kind
        .chars()
        .filter(|ch| ch.is_ascii_alphanumeric() || *ch == '-' || *ch == '_')
        .take(32)
        .collect();
    let response = state
        .http
        .post(&subscription.endpoint)
        .header("TTL", "86400")
        .header("Urgency", "high")
        .header("Topic", topic)
        .header("Content-Encoding", "aes128gcm")
        .header("Content-Type", "application/octet-stream")
        .header("Authorization", format!("vapid t={jwt}, k={public_key}"))
        .body(ciphertext)
        .send()
        .await
        .map_err(|err| {
            tracing::warn!(error = %err, "Web Push nie został wysłany");
            SendError::Other("WEB_PUSH_NETWORK".into())
        })?;
    let status = response.status().as_u16();
    if (200..300).contains(&status) {
        return Ok(());
    }
    if status == 404 || status == 410 {
        return Err(SendError::Gone);
    }
    tracing::warn!(status, "push service odrzucił Web Push");
    Err(SendError::Other(format!("WEB_PUSH_HTTP_{status}")))
}

fn endpoint_origin(endpoint: &str) -> Option<String> {
    let url = reqwest::Url::parse(endpoint).ok()?;
    if url.scheme() != "https" {
        return None;
    }
    Some(url.origin().ascii_serialization())
}

fn ephemeral_keypair() -> (SecretKey, Vec<u8>) {
    let secret = SecretKey::random(&mut rand_core_compat());
    let public = secret.public_key().to_sec1_bytes().to_vec();
    (secret, public)
}

/// p256 0.13 oczekuje rand_core 0.6; nasz `rand` jest nowszy, więc
/// losowość bierzemy z getrandom przez własny adapter CryptoRng.
struct OsRngCompat;

fn rand_core_compat() -> OsRngCompat {
    OsRngCompat
}

impl p256::elliptic_curve::rand_core::RngCore for OsRngCompat {
    fn next_u32(&mut self) -> u32 {
        let mut bytes = [0u8; 4];
        self.fill_bytes(&mut bytes);
        u32::from_le_bytes(bytes)
    }
    fn next_u64(&mut self) -> u64 {
        let mut bytes = [0u8; 8];
        self.fill_bytes(&mut bytes);
        u64::from_le_bytes(bytes)
    }
    fn fill_bytes(&mut self, dest: &mut [u8]) {
        getrandom_fill(dest);
    }
    fn try_fill_bytes(
        &mut self,
        dest: &mut [u8],
    ) -> Result<(), p256::elliptic_curve::rand_core::Error> {
        self.fill_bytes(dest);
        Ok(())
    }
}

impl p256::elliptic_curve::rand_core::CryptoRng for OsRngCompat {}

fn getrandom_fill(dest: &mut [u8]) {
    use std::io::Read;
    // /dev/urandom jest dostępny na OCI i w CI; awaryjnie mieszamy czas
    // i adres, żeby nigdy nie zwrócić zerowego klucza efemerycznego.
    if let Ok(mut file) = std::fs::File::open("/dev/urandom") {
        if file.read_exact(dest).is_ok() {
            return;
        }
    }
    let seed = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_nanos())
        .unwrap_or(0);
    let mut state = seed ^ (dest.as_ptr() as u128).rotate_left(17);
    for byte in dest.iter_mut() {
        state = state
            .wrapping_mul(6364136223846793005)
            .wrapping_add(1442695040888963407);
        *byte = (state >> 64) as u8;
    }
}

fn random_bytes<const N: usize>() -> [u8; N] {
    let mut bytes = [0u8; N];
    getrandom_fill(&mut bytes);
    bytes
}

/// Szyfrowanie ładunku wg RFC 8291 (aes128gcm). Zwraca kompletne ciało
/// żądania: salt || rs || idlen || klucz efemeryczny || szyfrogram.
pub fn encrypt_payload(
    sender_secret: &SecretKey,
    sender_public: &[u8],
    receiver_public: &[u8],
    auth_secret: &[u8],
    salt: &[u8; 16],
    plaintext: &[u8],
) -> Option<Vec<u8>> {
    let receiver = PublicKey::from_sec1_bytes(receiver_public).ok()?;
    let shared =
        p256::ecdh::diffie_hellman(sender_secret.to_nonzero_scalar(), receiver.as_affine());
    let ecdh_secret = shared.raw_secret_bytes();
    // IKM = HKDF(auth_secret, ecdh_secret, "WebPush: info\0" || ua_public || as_public)
    let mut info = Vec::with_capacity(14 + receiver_public.len() + sender_public.len());
    info.extend_from_slice(b"WebPush: info\0");
    info.extend_from_slice(receiver_public);
    info.extend_from_slice(sender_public);
    let hkdf = Hkdf::<Sha256>::new(Some(auth_secret), ecdh_secret);
    let mut ikm = [0u8; 32];
    hkdf.expand(&info, &mut ikm).ok()?;
    let hkdf = Hkdf::<Sha256>::new(Some(salt), &ikm);
    let mut cek = [0u8; 16];
    hkdf.expand(b"Content-Encoding: aes128gcm\0", &mut cek)
        .ok()?;
    let mut nonce = [0u8; 12];
    hkdf.expand(b"Content-Encoding: nonce\0", &mut nonce).ok()?;
    let cipher = Aes128Gcm::new(Key::<Aes128Gcm>::from_slice(&cek));
    let mut padded = plaintext.to_vec();
    padded.push(0x02); // delimiter ostatniego rekordu (RFC 8188)
    let ciphertext = cipher
        .encrypt(Nonce::from_slice(&nonce), padded.as_ref())
        .ok()?;
    let mut body = Vec::with_capacity(16 + 4 + 1 + sender_public.len() + ciphertext.len());
    body.extend_from_slice(salt);
    body.extend_from_slice(&4096u32.to_be_bytes());
    body.push(u8::try_from(sender_public.len()).ok()?);
    body.extend_from_slice(sender_public);
    body.extend_from_slice(&ciphertext);
    Some(body)
}

/// JWT VAPID (ES256): aud = origin push service, sub = kontakt właściciela.
pub fn vapid_jwt(private_key: &[u8], audience: &str, subject: &str, exp: i64) -> Option<String> {
    let signing = SigningKey::from_slice(private_key).ok()?;
    let header = b64url_encode(br#"{"typ":"JWT","alg":"ES256"}"#);
    let claims = json!({ "aud": audience, "exp": exp, "sub": subject }).to_string();
    let signing_input = format!("{header}.{}", b64url_encode(claims.as_bytes()));
    let signature: Signature = signing.sign(signing_input.as_bytes());
    Some(format!(
        "{signing_input}.{}",
        b64url_encode(&signature.to_bytes())
    ))
}

#[cfg(test)]
mod tests {
    use super::*;
    use p256::ecdsa::VerifyingKey;
    use p256::ecdsa::signature::Verifier;

    #[test]
    fn payload_roundtrip_decrypts_like_a_browser() {
        // Strona odbiorcy (przeglądarka) odszyfrowuje wg RFC 8291.
        let receiver_secret = SecretKey::from_slice(&[7u8; 32]).expect("klucz odbiorcy");
        let receiver_public = receiver_secret.public_key().to_sec1_bytes().to_vec();
        let auth_secret = [9u8; 16];
        let (sender_secret, sender_public) = ephemeral_keypair();
        let salt = [3u8; 16];
        let plaintext = br#"{"title":"Plan na dzis","body":"Rwanie 70%"}"#;
        let body = encrypt_payload(
            &sender_secret,
            &sender_public,
            &receiver_public,
            &auth_secret,
            &salt,
            plaintext,
        )
        .expect("szyfrowanie");
        assert_eq!(&body[..16], &salt);
        assert_eq!(&body[16..20], &4096u32.to_be_bytes());
        assert_eq!(body[20], 65);
        assert_eq!(&body[21..86], sender_public.as_slice());

        let sender_pub = PublicKey::from_sec1_bytes(&body[21..86]).expect("klucz nadawcy");
        let shared =
            p256::ecdh::diffie_hellman(receiver_secret.to_nonzero_scalar(), sender_pub.as_affine());
        let mut info = Vec::new();
        info.extend_from_slice(b"WebPush: info\0");
        info.extend_from_slice(&receiver_public);
        info.extend_from_slice(&sender_public);
        let hkdf = Hkdf::<Sha256>::new(Some(&auth_secret), shared.raw_secret_bytes());
        let mut ikm = [0u8; 32];
        hkdf.expand(&info, &mut ikm).expect("ikm");
        let hkdf = Hkdf::<Sha256>::new(Some(&salt), &ikm);
        let mut cek = [0u8; 16];
        hkdf.expand(b"Content-Encoding: aes128gcm\0", &mut cek)
            .expect("cek");
        let mut nonce = [0u8; 12];
        hkdf.expand(b"Content-Encoding: nonce\0", &mut nonce)
            .expect("nonce");
        let cipher = Aes128Gcm::new(Key::<Aes128Gcm>::from_slice(&cek));
        let decrypted = cipher
            .decrypt(Nonce::from_slice(&nonce), &body[86..])
            .expect("odszyfrowanie");
        assert_eq!(decrypted.last(), Some(&0x02));
        assert_eq!(&decrypted[..decrypted.len() - 1], plaintext);
    }

    #[test]
    fn vapid_jwt_signature_verifies_with_public_key() {
        let private = [11u8; 32];
        let secret = SecretKey::from_slice(&private).expect("klucz");
        let public = secret.public_key().to_sec1_bytes().to_vec();
        let jwt = vapid_jwt(
            &private,
            "https://fcm.googleapis.com",
            "mailto:admin@example.org",
            1_900_000_000,
        )
        .expect("jwt");
        let parts: Vec<&str> = jwt.split('.').collect();
        assert_eq!(parts.len(), 3);
        let claims: serde_json::Value =
            serde_json::from_slice(&b64url_decode(parts[1]).expect("claims")).expect("json");
        assert_eq!(claims["aud"], "https://fcm.googleapis.com");
        assert_eq!(claims["sub"], "mailto:admin@example.org");
        let signature =
            Signature::from_slice(&b64url_decode(parts[2]).expect("podpis")).expect("sygnatura");
        let verifying = VerifyingKey::from_sec1_bytes(&public).expect("klucz publiczny");
        verifying
            .verify(format!("{}.{}", parts[0], parts[1]).as_bytes(), &signature)
            .expect("podpis ES256");
    }

    #[test]
    fn endpoint_origin_requires_https() {
        assert_eq!(
            endpoint_origin("https://fcm.googleapis.com/fcm/send/abc").as_deref(),
            Some("https://fcm.googleapis.com")
        );
        assert_eq!(endpoint_origin("http://example.org/push"), None);
        assert_eq!(endpoint_origin("nie-url"), None);
    }
}
