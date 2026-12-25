"use client";

import { FormEvent, useEffect, useState } from "react";
import { Banner, Button, Card, Field, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { t } from "@/lib/i18n/pl";

type PushTarget = {
  id: string;
  login: string;
  display_name: string;
  devices: number;
  athlete_devices?: number;
  trainer_devices?: number;
};

type PushResult = {
  fcm: boolean;
  devices: number;
  accepted: number;
  failed: boolean;
  error?: string | null;
};

function pushErrorText(code?: string | null) {
  switch (code) {
    case "FCM_NOT_CONFIGURED":
      return "Serwer nie ma konfiguracji Firebase (FCM_PROJECT_ID, FCM_CLIENT_EMAIL, FCM_PRIVATE_KEY). Ustaw zmienne na serwerze i zrestartuj backend.";
    case "FCM_AUTH":
      return "Serwer nie mógł uwierzytelnić się w Firebase — sprawdź klucz konta usługi (FCM_CLIENT_EMAIL / FCM_PRIVATE_KEY).";
    case "SENDER_ID_MISMATCH":
      return "Projekt Firebase na serwerze nie pasuje do aplikacji Android (SENDER_ID_MISMATCH) — google-services.json i FCM_PROJECT_ID muszą być z tego samego projektu.";
    case "UNREGISTERED":
      return "Zarejestrowane tokeny były martwe i zostały usunięte. Otwórz aplikację na telefonie (zarejestruje się ponownie) i wyślij test jeszcze raz.";
    case "NOT_FOUND":
      return "Firebase zwrócił NOT_FOUND — najczęściej zły FCM_PROJECT_ID na serwerze. Tokeny telefonów zostały zachowane.";
    default:
      return code ? `Firebase odrzucił wysyłkę (${code}).` : null;
  }
}

function phoneCount(count: number) {
  const mod10 = count % 10;
  const mod100 = count % 100;
  if (count === 1) return "1 telefon";
  if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return `${count} telefony`;
  return `${count} telefonów`;
}

export function PushTest() {
  const [targets, setTargets] = useState<PushTarget[] | null>(null);
  const [fcmConfigured, setFcmConfigured] = useState<boolean | null>(null);
  const [userId, setUserId] = useState("");
  const [app, setApp] = useState<"" | "athlete" | "trainer">("");
  const [audience, setAudience] = useState<"" | "athlete" | "coach">("");
  const [title, setTitle] = useState("Test powiadomienia");
  const [text, setText] = useState("Wiadomość testowa ze SlavSztanga.");
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function loadTargets(keepSelection = false) {
    const data = await api<{ targets: PushTarget[]; fcm_configured?: boolean }>("/admin/devices");
    setTargets(data.targets);
    setFcmConfigured(data.fcm_configured ?? null);
    setUserId((current) =>
      keepSelection && data.targets.some((target) => target.id === current)
        ? current
        : data.targets[0]?.id ?? "",
    );
  }

  useEffect(() => {
    api<{ targets: PushTarget[]; fcm_configured?: boolean }>("/admin/devices")
      .then((data) => {
        setTargets(data.targets);
        setFcmConfigured(data.fcm_configured ?? null);
        setUserId(data.targets[0]?.id ?? "");
      })
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);

  async function send(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setInfo(null);
    setPending(true);
    try {
      const result = await api<PushResult>("/admin/notifications/test", {
        method: "POST",
        body: JSON.stringify({ user_id: userId, title, body: text, app: app || null, audience: audience || null, role: audience || null }),
      });
      if (result.accepted < 1) {
        setError(
          pushErrorText(result.error) ??
            "Telefon nie przyjął powiadomienia. Otwórz aplikację Android, zezwól na powiadomienia i spróbuj ponownie.",
        );
      } else if (result.accepted < result.devices) {
        setInfo(`Wysłano na ${result.accepted} z ${result.devices} urządzeń Android.`);
      } else {
        setInfo(`Wysłano na ${result.accepted} urządzeń Android.`);
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t.error);
    } finally {
      setPending(false);
      // Lista telefonów ma być świeża po wysyłce — martwe tokeny mogły
      // zostać usunięte, a stara lista pokazywała nieaktualną liczbę.
      loadTargets(true).catch(() => undefined);
    }
  }

  return (
    <Card>
      <h2 className="text-lg font-extrabold">Test powiadomienia na Androidzie</h2>
      <p className="mt-1 text-sm text-mute">
        Wiadomość trafia na telefony z aplikacją, zalogowane na wybrane konto. Telefon musi pozwolić na powiadomienia.
      </p>
      {fcmConfigured === false ? (
        <div className="mt-3"><Banner kind="error">{pushErrorText("FCM_NOT_CONFIGURED")}</Banner></div>
      ) : null}
      {error ? <div className="mt-3"><Banner kind="error">{error}</Banner></div> : null}
      {info ? <div className="mt-3"><Banner kind="ok">{info}</Banner></div> : null}
      {targets === null && !error ? <div className="mt-4"><Pending /></div> : null}
      {targets && targets.length === 0 ? (
        <p className="mt-4 text-sm text-mute">Żaden telefon nie jest jeszcze zarejestrowany. Otwórz aplikację Android i zaloguj się.</p>
      ) : null}
      {targets && targets.length > 0 ? (
        <form onSubmit={send} className="mt-4 flex flex-col gap-4">
          <Field label="Konto">
            <select className={fieldClass} value={userId} onChange={(e) => setUserId(e.target.value)}>
              {targets.map((target) => (
                <option key={target.id} value={target.id}>
                  {target.display_name} ({target.login}) · {phoneCount(target.devices)} (zawodnik: {target.athlete_devices ?? 0}, trener: {target.trainer_devices ?? 0})
                </option>
              ))}
            </select>
          </Field>
          <Field label="Aplikacja" hint="Push jest personalny: trafia tylko na urządzenia wybranego konta, opcjonalnie tylko do jednej aplikacji.">
            <select className={fieldClass} value={app} onChange={(e) => setApp(e.target.value as "" | "athlete" | "trainer")}>
              <option value="">Wszystkie urządzenia konta (Android)</option>
              <option value="athlete">Tylko aplikacja zawodnika</option>
              <option value="trainer">Tylko aplikacja trenera</option>
            </select>
          </Field>
          <Field label="Rola powiadomienia">
            <select className={fieldClass} value={audience} onChange={(e) => setAudience(e.target.value as "" | "athlete" | "coach")}>
              <option value="">Bez roli / wszystkie</option>
              <option value="athlete">Zawodnik</option>
              <option value="coach">Trener</option>
            </select>
          </Field>
          <Field label="Tytuł">
            <input className={fieldClass} value={title} maxLength={80} onChange={(e) => setTitle(e.target.value)} />
          </Field>
          <Field label="Treść">
            <textarea className={fieldClass} value={text} maxLength={500} rows={3} onChange={(e) => setText(e.target.value)} />
          </Field>
          <Button type="submit" disabled={pending || !userId}>
            {pending ? t.loading : "Wyślij test"}
          </Button>
        </form>
      ) : null}
    </Card>
  );
}
