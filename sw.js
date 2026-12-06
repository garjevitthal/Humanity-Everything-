"use strict";

const CACHE_NAME = "lifeguard-ai-v3.1";

const APP_FILES = [
  "./",
  "./index.html",
  "./lifeguard-notification-icon.svg",
  "./lifeguard-notification-badge.svg"
];

self.addEventListener("install", event => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then(cache => cache.addAll(APP_FILES).catch(() => {}))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", event => {
  event.waitUntil(
    caches.keys()
      .then(keys => Promise.all(
        keys.filter(key => key !== CACHE_NAME).map(key => caches.delete(key))
      ))
      .then(() => self.clients.claim())
  );
});

self.addEventListener("push", event => {
  let data = {};

  try {
    data = event.data ? event.data.json() : {};
  } catch {
    data = {
      body: event.data ? event.data.text() : "New safety update."
    };
  }

  const title = String(data.title || "LifeGuard AI Alert").slice(0, 120);

  const options = {
    body: String(data.body || "Open LifeGuard AI to review this update.").slice(0, 250),
    icon: "./lifeguard-notification-icon.svg",
    badge: "./lifeguard-notification-badge.svg",
    tag: String(data.tag || "lifeguard-ai-alert").slice(0, 100),
    data: { url: "./" }
  };

  event.waitUntil(
    self.registration.showNotification(title, options)
  );
});

self.addEventListener("notificationclick", event => {
  event.notification.close();

  event.waitUntil((async () => {
    const windows = await self.clients.matchAll({
      type: "window",
      includeUncontrolled: true
    });

    for (const client of windows) {
      if ("focus" in client) {
        await client.focus();
        return;
      }
    }

    await self.clients.openWindow("./");
  })());
});
