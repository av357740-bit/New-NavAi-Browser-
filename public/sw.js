// Service worker for Study Tracker PWA v2.19.4 (Instant Cache-First Versioned JS + SWR CDN/Firebase Cache + Fresh HTML Priority + Live Cloud API + Desktop Notification Deep-Link)
const CACHE_NAME = 'study-tracker-shell-v2.19.4-b2243';
const SHELL_ASSETS = [
  '/',
  '/manifest.json',
  '/icon-192.png',
  '/icon-512.png',
  '/favicon.png',
  '/app-1.js?v=2.19.4&b=2243',
  '/app-2.js?v=2.19.4&b=2243',
  '/app-3.js?v=2.19.4&b=2243',
  '/app-4.js?v=2.19.4&b=2243',
  '/clock-notify-engine.js?v=2.19.4&b=2243',
  '/firebase-boot.js?v=2.19.4&b=2243'
];

const TRUSTED_CDN_HOSTS = new Set([
  'cdn.tailwindcss.com',
  'cdn.jsdelivr.net',
  'cdnjs.cloudflare.com',
  'fonts.googleapis.com',
  'fonts.gstatic.com',
  'www.gstatic.com'
]);

self.addEventListener('install', event => {
  self.skipWaiting();
  event.waitUntil(
    caches.open(CACHE_NAME).then(cache =>
      Promise.allSettled(SHELL_ASSETS.map(u => cache.add(u).catch(() => {})))
    )
  );
});

self.addEventListener('activate', event => {
  event.waitUntil(
    Promise.all([
      self.clients.claim(),
      caches.keys().then(names => Promise.all(names.filter(n => n !== CACHE_NAME).map(n => caches.delete(n))))
    ])
  );
});

self.addEventListener('message', event => {
  const msg = event && event.data;
  if (!msg) return;
  if (msg === 'SKIP_WAITING' || msg.type === 'SKIP_WAITING') {
    self.skipWaiting();
    return;
  }
  if (msg.type === 'SHOW_NOTIFICATION' && self.registration && typeof self.registration.showNotification === 'function') {
    const title = String(msg.title || 'Study Tracker');
    const options = {
      body: String(msg.body || ''),
      icon: msg.icon || '/icon-192.png',
      badge: msg.badge || '/icon-192.png',
      tag: msg.tag || ('st_' + Date.now()),
      silent: Boolean(msg.silent),
      renotify: Boolean(msg.renotify),
      requireInteraction: Boolean(msg.requireInteraction),
      data: {
        tab: String(msg.tab || 'home'),
        subTab: String(msg.subTab || ''),
        itemId: String(msg.itemId || ''),
        url: String(msg.url || '/')
      }
    };
    event.waitUntil(self.registration.showNotification(title, options).catch(() => {}));
  }
});

self.addEventListener('notificationclick', event => {
  event.notification.close();
  const data = (event.notification && event.notification.data) || {};
  const tab = String(data.tab || 'home');
  const subTab = String(data.subTab || '');
  const itemId = String(data.itemId || '');
  const targetParams = new URLSearchParams();
  if (tab) targetParams.set('deepLink', tab);
  if (subTab) targetParams.set('subTab', subTab);
  if (itemId) targetParams.set('itemId', itemId);
  const targetUrl = '/?' + targetParams.toString();

  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(clientList => {
      for (let i = 0; i < clientList.length; i++) {
        const client = clientList[i];
        if (client && client.url && client.url.startsWith(self.location.origin)) {
          try {
            client.postMessage({ type: 'st_deep_link', tab, subTab, itemId });
          } catch (_) {}
          if (typeof client.focus === 'function') {
            return client.focus();
          }
        }
      }
      if (self.clients.openWindow) {
        return self.clients.openWindow(targetUrl);
      }
      return undefined;
    })
  );
});

self.addEventListener('fetch', event => {
  const req = event.request;
  if (!req || req.method !== 'GET') return;
  const url = new URL(req.url);

  // 1. Trusted CDN assets (Tailwind, Lucide, Chart.js, Sortable, Marked, jsPDF, Fonts):
  // Cache-First with silent background refresh (SWR) -> 0ms load on refresh + 100% offline support!
  if (url.origin !== self.location.origin) {
    if (!TRUSTED_CDN_HOSTS.has(url.hostname)) return;
    event.respondWith(
      caches.open(CACHE_NAME).then(cache =>
        cache.match(req).then(cached => {
          const networkFetch = fetch(req).then(res => {
            if (res && (res.status === 200 || res.type === 'opaque')) {
              cache.put(req, res.clone()).catch(() => {});
            }
            return res;
          }).catch(() => cached);
          return cached || networkFetch;
        })
      )
    );
    return;
  }

  // 2. Always keep API, OAuth, Portal redirects, and SSE 100% live
  if (url.pathname.startsWith('/api/') || url.pathname.startsWith('/oauth/') || url.pathname.startsWith('/portal/')) {
    return;
  }

  // 3. Versioned app JS bundles (/app-*.js?v=...&b=..., /firebase-boot.js?v=...&b=...) & static icons:
  // Immutable per build -> Cache-First (0ms on refresh; automatically busts on every version deploy!)
  const isVersionedBundle = /^\/(app-[1234]|clock-notify-engine|firebase-boot)\.js$/i.test(url.pathname) && url.search.includes('v=');
  const isStaticAsset = /\.(png|ico|svg|webp|woff2?)$/i.test(url.pathname) || url.pathname === '/manifest.json';
  if (isVersionedBundle || isStaticAsset) {
    event.respondWith(
      caches.open(CACHE_NAME).then(cache =>
        cache.match(req).then(cached => {
          if (cached) return cached;
          return fetch(req).then(res => {
            if (res && res.status === 200 && res.type === 'basic') {
              cache.put(req, res.clone()).catch(() => {});
            }
            return res;
          });
        })
      )
    );
    return;
  }

  // 4. HTML Navigation (/ or index.html): Network-First with 2500ms timeout fallback to SW cache
  // Lets PC PWA & mobile deliver fresh deployments immediately while preserving fast offline boot!
  if (req.mode === 'navigate' || url.pathname === '/' || url.pathname.endsWith('.html')) {
    event.respondWith(
      caches.open(CACHE_NAME).then(cache =>
        cache.match(req).then(cachedMatch =>
          cache.match('/').then(cachedRoot => {
            const cached = cachedMatch || cachedRoot;
            const netPromise = fetch(req, { cache: 'no-cache' }).then(res => {
              if (res && res.status === 200 && res.type === 'basic') {
                cache.put(req, res.clone()).catch(() => {});
                if (url.pathname === '/') cache.put('/', res.clone()).catch(() => {});
              }
              return res;
            });
            if (!cached) {
              return netPromise.catch(() => Response.error());
            }
            return new Promise(resolve => {
              let settled = false;
              const timer = setTimeout(() => {
                if (!settled) { settled = true; resolve(cached); }
              }, 2500);
              netPromise.then(res => {
                clearTimeout(timer);
                if (!settled) { settled = true; resolve(res); }
              }).catch(() => {
                clearTimeout(timer);
                if (!settled) { settled = true; resolve(cached); }
              });
            });
          })
        )
      )
    );
    return;
  }

  // 5. All other same-origin static files: Network-First with cache fallback
  event.respondWith(
    fetch(req)
      .then(res => {
        if (res && res.status === 200 && res.type === 'basic') {
          const copy = res.clone();
          caches.open(CACHE_NAME).then(cache => cache.put(req, copy)).catch(() => {});
        }
        return res;
      })
      .catch(() => caches.match(req).then(cached => cached || Response.error()))
  );
});
