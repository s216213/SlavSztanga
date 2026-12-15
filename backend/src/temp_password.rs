//! Hasło tymczasowe przechowywane do pierwszego logowania użytkownika,
//! żeby superadmin mógł je podejrzeć. W bazie leży wyłącznie szyfrogram
//! ChaCha20-Poly1305 (AEAD) — nigdy plaintext. Kasowane, gdy użytkownik
//! ustawi własne hasło.
//!
//! Klucz: `TEMP_PASSWORD_KEY` z env (zalecane: 32 bajty hex albo base64;
//! dłuższa fraza też działa — jest hashowana SHA-256 z separacją domeny).
//! Bez tej zmiennej klucz jest wyprowadzany z `JWT_SECRET`, więc istniejące
//! wdrożenia działają bez nowej zmiennej, ale osobny klucz jest bezpieczniejszy
//! (rotacja JWT nie unieważnia wtedy zapisanych haseł tymczasowych).

use crate::config::Config;
use crate::error::AppError;
use chacha20poly1305::aead::{Aead, KeyInit};
use chacha20poly1305::{ChaCha20Poly1305, Key, Nonce};
use rand::RngExt;
use sha2::{Digest, Sha256};

const DOMAIN: &str = "slavsztanga:temp-password:v1:";

fn key_bytes(config: &Config) -> [u8; 32] {
    if let Some(raw) = config
        .temp_password_key
        .as_deref()
        .map(str::trim)
        .filter(|value| !value.is_empty())
    {
        if let Ok(bytes) = hex::decode(raw) {
            if let Ok(key) = <[u8; 32]>::try_from(bytes.as_slice()) {
                return key;
            }
        }
        if let Some(bytes) = base64_decode(raw) {
            if let Ok(key) = <[u8; 32]>::try_from(bytes.as_slice()) {
                return key;
            }
        }
        return Sha256::digest(format!("{DOMAIN}{raw}").as_bytes()).into();
    }
    Sha256::digest(format!("{DOMAIN}{}", config.jwt_secret).as_bytes()).into()
}

pub fn encrypt(config: &Config, plaintext: &str) -> Result<String, AppError> {
    let cipher = ChaCha20Poly1305::new(Key::from_slice(&key_bytes(config)));
    let mut nonce = [0_u8; 12];
    rand::rng().fill(&mut nonce);
    let ciphertext = cipher
        .encrypt(Nonce::from_slice(&nonce), plaintext.as_bytes())
        .map_err(|_| AppError::internal(anyhow::anyhow!("szyfrowanie hasła tymczasowego")))?;
    Ok(format!(
        "v1:{}:{}",
        hex::encode(nonce),
        hex::encode(ciphertext)
    ))
}

pub fn decrypt(config: &Config, stored: &str) -> Result<String, AppError> {
    let mut parts = stored.split(':');
    let (Some("v1"), Some(nonce_hex), Some(cipher_hex), None) =
        (parts.next(), parts.next(), parts.next(), parts.next())
    else {
        return Err(AppError::internal(anyhow::anyhow!(
            "nieznany format hasła tymczasowego"
        )));
    };
    let nonce = hex::decode(nonce_hex)
        .map_err(|_| AppError::internal(anyhow::anyhow!("uszkodzone hasło tymczasowe")))?;
    let ciphertext = hex::decode(cipher_hex)
        .map_err(|_| AppError::internal(anyhow::anyhow!("uszkodzone hasło tymczasowe")))?;
    if nonce.len() != 12 {
        return Err(AppError::internal(anyhow::anyhow!(
            "uszkodzone hasło tymczasowe"
        )));
    }
    let cipher = ChaCha20Poly1305::new(Key::from_slice(&key_bytes(config)));
    let plaintext = cipher
        .decrypt(Nonce::from_slice(&nonce), ciphertext.as_slice())
        .map_err(|_| {
            AppError::internal(anyhow::anyhow!(
                "nie udało się odszyfrować hasła tymczasowego (zmieniony klucz?)"
            ))
        })?;
    String::from_utf8(plaintext)
        .map_err(|_| AppError::internal(anyhow::anyhow!("uszkodzone hasło tymczasowe")))
}

fn base64_decode(raw: &str) -> Option<Vec<u8>> {
    let mut values = Vec::with_capacity(raw.len());
    for ch in raw.chars() {
        let value = match ch {
            'A'..='Z' => ch as u8 - b'A',
            'a'..='z' => ch as u8 - b'a' + 26,
            '0'..='9' => ch as u8 - b'0' + 52,
            '+' => 62,
            '/' => 63,
            '=' => break,
            _ => return None,
        };
        values.push(value);
    }
    let mut out = Vec::with_capacity(values.len() * 3 / 4);
    for chunk in values.chunks(4) {
        if chunk.len() < 2 {
            return None;
        }
        out.push((chunk[0] << 2) | (chunk[1] >> 4));
        if chunk.len() > 2 {
            out.push((chunk[1] << 4) | (chunk[2] >> 2));
        }
        if chunk.len() > 3 {
            out.push((chunk[2] << 6) | chunk[3]);
        }
    }
    Some(out)
}

#[cfg(test)]
mod tests {
    use super::{decrypt, encrypt};
    use crate::config::Config;

    fn config(temp_key: Option<&str>) -> Config {
        Config {
            database_url: "sqlite::memory:".into(),
            redis_url: None,
            bind: "127.0.0.1:0".into(),
            jwt_secret: "test-secret-test-secret-test-secret-1234".into(),
            temp_password_key: temp_key.map(str::to_string),
            access_ttl_secs: 900,
            refresh_ttl_secs: 3600,
            cors_origins: Vec::new(),
            cookie_secure: false,
            trust_proxy: false,
            login_limit: 10,
            superadmin_login: "admin".into(),
            superadmin_password: String::new(),
            superadmin_name: "Admin".into(),
            superadmin_sex: "male".into(),
            fcm_project_id: None,
            fcm_client_email: None,
            fcm_private_key: None,
        }
    }

    #[test]
    fn roundtrip_without_dedicated_key() {
        let config = config(None);
        let stored = encrypt(&config, "TempHaslo123").expect("szyfruj");
        assert!(!stored.contains("TempHaslo123"));
        assert_eq!(
            decrypt(&config, &stored).expect("odszyfruj"),
            "TempHaslo123"
        );
    }

    #[test]
    fn roundtrip_with_hex_key_and_wrong_key_fails() {
        let key = "00".repeat(32);
        let stored = encrypt(&config(Some(&key)), "TempHaslo123").expect("szyfruj");
        assert_eq!(
            decrypt(&config(Some(&key)), &stored).expect("odszyfruj"),
            "TempHaslo123"
        );
        let other = "ff".repeat(32);
        assert!(decrypt(&config(Some(&other)), &stored).is_err());
    }

    #[test]
    fn tampered_ciphertext_fails() {
        let config = config(None);
        let stored = encrypt(&config, "TempHaslo123").expect("szyfruj");
        let mut tampered = stored.clone();
        tampered.push('0');
        assert!(decrypt(&config, &tampered).is_err());
        assert!(decrypt(&config, "plaintext").is_err());
    }
}
