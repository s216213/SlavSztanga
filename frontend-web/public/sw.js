/* SlavSztanga service worker: powłoka offline + ostatnio odwiedzone
   ekrany. API nigdy nie jest cache'owane tutaj (dane per konto trzyma
   cache aplikacji w lib/offline.ts, czyszczony przy wylogowaniu);
   cache'ujemy statyczną powłokę i HTML odwiedzonych nawigacji, żeby
   PWA otwierała się offline na ostatnim ekranie zamiast martwej strony. */
const CACHE = "slavsztanga-shell-v4";
const SHELL = ["/offline.html", "/manifest.webmanifest", "/brand/icon.svg", "/brand/icon.png"];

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
    // Nawigacja: najpierw sieć (świeży plan) i zapis kopii ekranu;
    // offline — ostatnia kopia tego ekranu, potem strona zapasowa.
    event.respondWith(
      fetch(request)
        .then((response) => {
          if (response.ok) {
            const copy = response.clone();
            caches.open(CACHE).then((cache) => cache.put(request, copy));
          }
          return response;
        })
        .catch(async () => {
          const cache = await caches.open(CACHE);
          return (
            (await cache.match(request)) ||
            (await cache.match("/offline.html")) ||
            Response.error()
          );
        }),
    );
    return;
  }

  // Statyczne assety: cache z odświeżaniem w tle.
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
