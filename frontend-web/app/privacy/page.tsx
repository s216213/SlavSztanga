import { CollapsibleBlock } from "@/components/collapsible";
import type { Metadata } from "next";

export const metadata: Metadata = {
  title: "Polityka prywatności — SlavSztanga",
  description:
    "Polityka prywatności platformy SlavSztanga: aplikacji zawodnika, aplikacji trenera i wersji webowej.",
  robots: { index: true, follow: true },
};

const sections: { title: string; body: string[] }[] = [
  {
    title: "1. Czym jest SlavSztanga",
    body: [
      "SlavSztanga to dziennik treningowy dwuboju olimpijskiego dla klubu CKS Slavia Ruda Śląska: aplikacja zawodnika, aplikacja trenera oraz wersja webowa. Platforma służy wyłącznie trenerowi i jego zawodnikom — nie ma publicznej rejestracji, kont nie można założyć samodzielnie.",
      "Administratorem danych jest trener prowadzący konto zawodnika w klubie. Kontakt w sprawach danych: przez trenera albo administratora platformy pod adresem slav-sztanga.duckdns.org.",
    ],
  },
  {
    title: "2. Jakie dane przetwarzamy",
    body: [
      "Dane konta: imię i nazwisko (lub nazwa wyświetlana), login, rola (zawodnik, trener, administrator klubu), przynależność do klubu i grupy treningowej. Hasła przechowujemy wyłącznie w postaci skrótu kryptograficznego — nie znamy haseł użytkowników.",
      "Dane treningowe: plany treningowe, wykonane serie i obciążenia, rekordy życiowe, masa ciała, kategoria wagowa, obecność na treningach, wyniki zawodów, ranking Sinclair oraz wiadomości wymieniane między trenerem a zawodnikiem w obrębie platformy.",
      "Dane techniczne: token powiadomień push urządzenia (Firebase Cloud Messaging), wersja aplikacji oraz dzienniki błędów potrzebne do utrzymania usługi. Aplikacja działa też offline — dane treningowe są wtedy zapisywane na urządzeniu i synchronizowane po powrocie sieci.",
    ],
  },
  {
    title: "3. Po co przetwarzamy dane",
    body: [
      "Wyłącznie do prowadzenia treningu: układania planów, rejestrowania wyników, komunikacji trener–zawodnik, powiadomień o planach i zawodach oraz statystyk formy. Nie wyświetlamy reklam, nie sprzedajemy danych i nie udostępniamy ich podmiotom trzecim w celach marketingowych.",
      "Powiadomienia push wysyłamy przez Firebase Cloud Messaging (Google) — do Google trafia wyłącznie token urządzenia i treść powiadomienia. Poza tym dane nie opuszczają serwera platformy.",
    ],
  },
  {
    title: "4. Kto widzi dane",
    body: [
      "Zawodnik widzi wyłącznie własne dane. Trener widzi dane swoich zawodników. Administrator klubu widzi dane klubu, a superadmin platformy — całość w zakresie niezbędnym do administracji. Ranking Sinclair w obrębie klubu jest widoczny dla członków klubu.",
    ],
  },
  {
    title: "5. Usuwanie konta i danych",
    body: [
      "Konto i dane usuwa trener lub administrator klubu na prośbę zawodnika — wystarczy zgłosić to trenerowi osobiście albo przez wiadomość w aplikacji. Po usunięciu konta dane treningowe zawodnika są kasowane z platformy; kopie zapasowe serwera są nadpisywane w ramach rotacji backupów. Szczegółowe kroki i zakres usuwanych danych: slav-sztanga.duckdns.org/delete-account.",
      "Wylogowanie w aplikacji usuwa z urządzenia lokalne dane konta i kolejkę synchronizacji.",
    ],
  },
  {
    title: "6. Bezpieczeństwo",
    body: [
      "Połączenie z platformą jest szyfrowane (HTTPS). Dostęp do danych wymaga logowania, a uprawnienia są egzekwowane po stronie serwera dla każdego żądania. Działania administracyjne zapisujemy w dzienniku audytu.",
    ],
  },
  {
    title: "7. Zmiany polityki",
    body: [
      "O istotnych zmianach tej polityki poinformujemy w aplikacji lub przez trenera. Aktualna wersja jest zawsze dostępna pod adresem slav-sztanga.duckdns.org/privacy.",
    ],
  },
];

export default function PrivacyPage() {
  return (
    <main className="mx-auto max-w-3xl px-6 py-12">
      <p className="mb-2 text-[30px] font-semibold tracking-[-0.02em]">
        SlavSztanga<span className="text-accent">.</span>
      </p>
      <h1 className="mb-2 text-2xl font-bold">Polityka prywatności</h1>
      <p className="mb-10 text-sm text-mute">
        Dotyczy aplikacji SlavSztanga (zawodnik), SlavSztanga Trener oraz wersji
        webowej. Obowiązuje od 17 grudnia 2026 r.
      </p>
      {sections.map((section) => (
        <CollapsibleBlock key={section.title} id={`privacy-${section.title}`} title={section.title} className="mb-8">
          {section.body.map((paragraph) => (
            <p key={paragraph.slice(0, 40)} className="mb-3 leading-relaxed">
              {paragraph}
            </p>
          ))}
        </CollapsibleBlock>
      ))}
    </main>
  );
}
