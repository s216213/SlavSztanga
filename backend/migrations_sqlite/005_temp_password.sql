-- Zaszyfrowane hasło tymczasowe (SQLite).

alter table users add column temp_password_enc text;
