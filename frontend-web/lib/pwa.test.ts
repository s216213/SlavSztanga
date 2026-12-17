import assert from "node:assert/strict";
import test from "node:test";
import { urlBase64ToUint8Array } from "./pwa-key.ts";

test("klucz VAPID base64url zamienia się na bajty punktu P-256", () => {
  // Punkt testowy: 0x04 + 64 bajty współrzędnych.
  const bytes = new Uint8Array(65);
  bytes[0] = 0x04;
  for (let i = 1; i < 65; i += 1) bytes[i] = i;
  const encoded = Buffer.from(bytes).toString("base64url");
  assert.deepEqual(urlBase64ToUint8Array(encoded), bytes);
});

test("konwersja radzi sobie z paddingiem i znakami url-safe", () => {
  assert.deepEqual(urlBase64ToUint8Array("-_8"), new Uint8Array([0xfb, 0xff]));
  assert.deepEqual(urlBase64ToUint8Array("aGk="), new Uint8Array([104, 105]));
});
