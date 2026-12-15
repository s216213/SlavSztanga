-- Zaszyfrowane hasło tymczasowe (ChaCha20-Poly1305), tylko do pierwszego
-- logowania. Kasowane po ustawieniu własnego hasła. Nigdy plaintext.

alter table users add column temp_password_enc text;
