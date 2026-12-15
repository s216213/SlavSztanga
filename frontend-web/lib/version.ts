/** Wersja z VERSION.toml — ustawiana przy buildzie Dockera / CI albo domyślna z pliku. */
export const APP_VERSION =
  process.env.NEXT_PUBLIC_APP_VERSION?.trim() || "0.1.0";
