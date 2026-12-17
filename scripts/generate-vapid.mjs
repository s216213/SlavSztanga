#!/usr/bin/env node
/**
 * Generuje parę kluczy VAPID (Web Push) do wklejenia w .env na serwerze.
 * Kluczy NIE commitujemy — prywatny istnieje tylko w env produkcji.
 * Użycie: node scripts/generate-vapid.mjs [mailto:twoj@email]
 */
import { generateKeyPairSync } from "node:crypto";

const subject = process.argv[2] || "mailto:admin@slav-sztanga.duckdns.org";
const { publicKey, privateKey } = generateKeyPairSync("ec", { namedCurve: "P-256" });
const pub = publicKey.export({ format: "jwk" });
const priv = privateKey.export({ format: "jwk" });
const publicBytes = Buffer.concat([
  Buffer.from([0x04]),
  Buffer.from(pub.x, "base64url"),
  Buffer.from(pub.y, "base64url"),
]);
console.log("# Wklej do .env na serwerze (OCI) i zrestartuj backend:");
console.log(`VAPID_PUBLIC_KEY=${publicBytes.toString("base64url")}`);
console.log(`VAPID_PRIVATE_KEY=${priv.d}`);
console.log(`VAPID_SUBJECT=${subject}`);
console.log("# Po restarcie /health pokaże web_push_configured: true.");
console.log("# Uwaga: zmiana kluczy unieważnia istniejące subskrypcje przeglądarek.");
