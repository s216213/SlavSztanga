/* SlavSztanga service worker: powłoka offline + Web Push.
   API nigdy nie jest cache'owane (dane osobiste i świeżość planu),
   cache'ujemy tylko statyczną powłokę i stronę offline. */
const CACHE = "slavsztanga-shell-v1";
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

  if (request.mode === "navigate") {
    // Nawigacja: najpierw sieć (świeży plan), offline — strona zapasowa.
    event.respondWith(
      fetch(request).catch(async () => {
        const cache = await caches.open(CACHE);
        return (await cache.match("/offline.html")) || Response.error();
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

self.addEventListener("push", (event) => {
  let payload = {};
  try {
    payload = event.data ? event.data.json() : {};
  } catch {
    payload = { body: event.data ? event.data.text() : "" };
  }
  const title = payload.title || "SlavSztanga";
  const options = {
    body: payload.body || "Masz nowe powiadomienie.",
    icon: "/brand/icon.png",
    badge: "/brand/icon.svg",
    lang: "pl",
    tag: payload.kind || "slavsztanga",
    data: { deep_link: payload.deep_link || "/notifications" },
  };
  event.waitUntil(self.registration.showNotification(title, options));
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const target = (event.notification.data && event.notification.data.deep_link) || "/notifications";
  event.waitUntil(
    self.clients
      .matchAll({ type: "window", includeUncontrolled: true })
      .then((clients) => {
        for (const client of clients) {
          if ("focus" in client) {
            client.navigate(target).catch(() => undefined);
            return client.focus();
          }
        }
        return self.clients.openWindow(target);
      }),
  );
});

/* Przeglądarka wymieniła subskrypcję — strona po otwarciu zapisze nową
   na koncie (service worker nie ma tokenu sesji). */
self.addEventListener("pushsubscriptionchange", (event) => {
  event.waitUntil(
    self.clients
      .matchAll({ type: "window", includeUncontrolled: true })
      .then((clients) =>
        clients.forEach((client) => client.postMessage({ type: "slavsztanga-push-changed" })),
      ),
  );
});
