/* SlavSztanga service worker: tylko statyczna powłoka offline.
   HTML zalogowanych ekranów NIGDY nie trafia do cache (wspólne
   urządzenie: następna osoba nie zobaczy cudzego ekranu), API też nie
   (dane per konto trzyma cache aplikacji w lib/offline.ts, czyszczony
   przy wylogowaniu). Offline nawigacja pokazuje stronę zapasową. */
const CACHE = "slavsztanga-shell-v5";
const SHELL = ["/offline.html", "/manifest.webmanifest", "/brand/icon.svg", "/brand/icon.png"];
/* Publiczne strony bez danych konta — jedyne HTML-e dopuszczone do cache. */
const PUBLIC_PAGES = ["/login", "/privacy", "/delete-account"];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches
      .open(CACHE)
      .then((cache) => cache.addAll(SHELL))
      .then(() => self.skipWaiting()),
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(keys.filter((key) => key !== CACHE).map((key) => caches.delete(key))),
      )
      .then(() => self.clients.claim()),
  );
});

function isStaticAsset(pathname) {
  return (
    pathname.startsWith("/_next/static/") ||
    pathname.startsWith("/brand/") ||
    pathname === "/manifest.webmanifest" ||
    pathname === "/offline.html" ||
    pathname === "/favicon.ico" ||
    pathname === "/icon.png" ||
    pathname === "/apple-icon.png"
  );
}

self.addEventListener("fetch", (event) => {
  const request = event.request;
  if (request.method !== "GET") return;
  const url = new URL(request.url);
  if (url.origin !== self.location.origin) return;
  if (url.pathname.startsWith("/api/") || url.pathname === "/health") return;
  // RSC nawigacji klienckiej nigdy z cache: po deployu stary payload
  // wskazuje usunięte chunki i strona kończy się błędem ładowania.
  if (
    url.searchParams.has("_rsc") ||
    request.headers.get("RSC") === "1" ||
    request.headers.has("Next-Router-State-Tree")
  ) {
    return;
  }

  if (request.mode === "navigate") {
    const publicPage = PUBLIC_PAGES.includes(url.pathname);
    event.respondWith(
      fetch(request)
        .then((response) => {
          // Kopię zapisujemy tylko dla stron publicznych; HTML panelu
          // (dane konta) nie zostaje na urządzeniu.
          if (response.ok && publicPage) {
            const copy = response.clone();
            caches.open(CACHE).then((cache) => cache.put(request, copy));
          }
          return response;
        })
        .catch(async () => {
          const cache = await caches.open(CACHE);
          if (publicPage) {
            const cached = await cache.match(request);
            if (cached) return cached;
          }
          return (await cache.match("/offline.html")) || Response.error();
        }),
    );
    return;
  }

  // Tylko statyczne assety: cache z odświeżaniem w tle. Reszta (w tym
  // ewentualne GET-y spoza /api) idzie prosto do sieci.
  if (!isStaticAsset(url.pathname)) return;
  event.respondWith(
    caches.open(CACHE).then(async (cache) => {
      const cached = await cache.match(request);
      const network = fetch(request)
        .then((response) => {
          if (response.ok) cache.put(request, response.clone());
          return response;
        })
        .catch(() => cached);
      return cached || network;
    }),
  );
});
