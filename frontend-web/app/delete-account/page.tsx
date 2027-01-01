import { CollapsibleBlock } from "@/components/collapsible";
import type { Metadata } from "next";

export const metadata: Metadata = {
  title: "Usuwanie konta — SlavSztanga",
  description:
    "Jak poprosić o usunięcie konta SlavSztanga i powiązanych z nim danych: kroki, zakres usuwanych danych i okresy przechowywania.",
  robots: { index: true, follow: true },
};

const sections: { title: string; body: string[] }[] = [
  {
    title: "1. Kogo dotyczy ta strona",
    body: [
      "Ta strona dotyczy aplikacji SlavSztanga (zawodnik) i SlavSztanga Trener oraz wersji webowej platformy SlavSztanga, wydawanych przez dewelopera Slavia Developers dla klubu CKS Slavia Ruda Śląska. Konta zakładają wyłącznie trenerzy dla swoich zawodników — nie ma publicznej rejestracji.",
    ],
  },
  {
    title: "2. Jak poprosić o usunięcie konta",
    body: [
      "Krok 1: zgłoś prośbę o usunięcie konta swojemu trenerowi — osobiście, przez wiadomość w aplikacji (Kontakt z trenerem) albo e-mailem na adres dewelopera: jakubgawron.dev.pl@gmail.com. W wiadomości podaj login konta SlavSztanga oraz imię i nazwisko, żebyśmy mogli zidentyfikować konto.",
      "Krok 2: trener lub administrator klubu potwierdzi Twoją tożsamość (np. osobiście na treningu albo odpowiadając na adres e-mail powiązany z kontem) i usunie konto w panelu administracyjnym platformy.",
      "Krok 3: otrzymasz potwierdzenie usunięcia konta. Cały proces trwa maksymalnie 30 dni od zgłoszenia, zwykle znacznie krócej. Po usunięciu konta nie będzie można się na nie zalogować ani odzyskać danych.",
    ],
  },
  {
    title: "3. Jakie dane zostaną usunięte",
    body: [
      "Usuwamy konto i wszystkie powiązane z nim dane: dane konta (imię i nazwisko lub nazwa wyświetlana, login, rola, przynależność do klubu i grupy), plany treningowe i ich przypisania, wpisy dziennika treningowego (serie, obciążenia, notatki), rekordy życiowe, masę ciała i kategorię wagową, obecność na treningach, zgłoszenia i wyniki zawodów, wiadomości wymieniane z trenerem w aplikacji oraz tokeny powiadomień push urządzeń.",
      "Dane zapisane lokalnie na telefonie (tryb offline) usuwa wylogowanie w aplikacji; po usunięciu konta aplikacja nie zsynchronizuje ich już z serwerem. Aplikację możesz też odinstalować z urządzenia.",
    ],
  },
  {
    title: "4. Jakie dane mogą zostać zachowane i jak długo",
    body: [
      "Kopie zapasowe serwera są nadpisywane w ramach rotacji backupów — dane usuniętego konta znikają z kopii zapasowych najpóźniej po 30 dniach od usunięcia konta.",
      "Dzienniki audytu działań administracyjnych i dzienniki błędów technicznych mogą być przechowywane dłużej wyłącznie w zakresie niezbędnym do bezpieczeństwa i utrzymania usługi; nie zawierają danych treningowych usuniętego konta.",
      "Wyniki zawodów opublikowane poza platformą (np. protokoły zawodów, rankingi klubowe) nie są objęte usunięciem konta w SlavSztandze — w tej sprawie zgłoś się do organizatora zawodów lub klubu.",
    ],
  },
  {
    title: "5. Kontakt",
    body: [
      "W sprawach usunięcia konta i danych: trener prowadzący konto w klubie CKS Slavia Ruda Śląska albo deweloper Slavia Developers pod adresem jakubgawron.dev.pl@gmail.com. Zasady przetwarzania danych opisuje polityka prywatności: slav-sztanga.duckdns.org/privacy.",
    ],
  },
];

export default function DeleteAccountPage() {
  return (
    <main className="mx-auto max-w-3xl px-6 py-12">
      <p className="mb-2 text-[30px] font-semibold tracking-[-0.02em]">
        SlavSztanga<span className="text-accent">.</span>
      </p>
      <h1 className="mb-2 text-2xl font-bold">Usuwanie konta i danych</h1>
      <p className="mb-10 text-sm text-mute">
        Dotyczy aplikacji SlavSztanga (zawodnik), SlavSztanga Trener oraz wersji
        webowej. Obowiązuje od 21 grudnia 2026 r.
      </p>
      {sections.map((section) => (
        <CollapsibleBlock key={section.title} id={`delete-account-${section.title}`} title={section.title} className="mb-8">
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
