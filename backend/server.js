
"use strict";

const http = require("node:http");

const PORT = Number(process.env.PORT || 3000);
const ALLOWED_ORIGIN = "https://garjevitthal.github.io";
const CACHE_MS = 60 * 1000;
const REQUEST_TIMEOUT_MS = 10000;

const FEEDS = [
  {
    name: "NDMA SACHET",
    url: "https://sachet.ndma.gov.in/cap_public_website/rss/rss_india.xml"
  },
  {
    name: "India Meteorological Department",
    url: "https://cap-sources.s3.amazonaws.com/in-imd-en/rss.xml"
  }
];

let cache = { expiresAt: 0, data: null };
let refreshPromise = null;

function send(res, status, data, corsOrigin = "") {
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
    "X-Frame-Options": "DENY",
    "Referrer-Policy": "no-referrer",
    ...(corsOrigin ? {
      "Access-Control-Allow-Origin": corsOrigin,
      "Vary": "Origin"
    } : {})
  });
  res.end(JSON.stringify(data));
}

function decodeXml(value = "") {
  return String(value)
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/&amp;/g, "&")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&#(\d+);/g, (_, n) => {
      const code = Number(n);
      return code > 0 && code <= 0x10ffff
        ? String.fromCodePoint(code) : "";
    })
    .replace(/&#x([0-9a-f]+);/gi, (_, n) => {
      const code = parseInt(n, 16);
      return code > 0 && code <= 0x10ffff
        ? String.fromCodePoint(code) : "";
    })
    .trim();
}

function tagValue(block, tag) {
  const match = block.match(new RegExp(
    `<${tag}\\b[^>]*>([\\s\\S]*?)<\\/${tag}\\s*>`,
    "i"
  ));
  return match ? decodeXml(match[1]) : "";
}

function getLink(block) {
  const atom = block.match(
    /<link\b[^>]*href=["']([^"']+)["'][^>]*\/?>/i
  );
  if (atom) return decodeXml(atom[1]);

  const rss = block.match(
    /<link\b[^>]*>([\s\S]*?)<\/link\s*>/i
  );
  return rss ? decodeXml(rss[1]) : "";
}

function validHttpsUrl(value) {
  try {
    const parsed = new URL(value);
    return parsed.protocol === "https:" ? parsed.href : "";
  } catch {
    return "";
  }
}

function parseFeed(xml, source) {
  const blocks = xml.match(
    /<(item|entry)\b[\s\S]*?<\/\1\s*>/gi
  ) || [];

  return blocks.slice(0, 50).map(block => {
    const title = tagValue(block, "title") ||
      "Official safety alert";

    const description =
      tagValue(block, "description") ||
      tagValue(block, "summary") ||
      tagValue(block, "content") ||
      "";

    const link = validHttpsUrl(getLink(block));

    const publishedAt =
      tagValue(block, "pubDate") ||
      tagValue(block, "published") ||
      tagValue(block, "updated") ||
      "";

    const id =
      tagValue(block, "guid") ||
      tagValue(block, "id") ||
      link ||
      `${source.name}:${title}:${publishedAt}`;

    return {
      id: id.slice(0, 500),
      title: title.slice(0, 300),
      description: description
        .replace(/<[^>]*>/g, " ")
        .slice(0, 1200),
      link,
      publishedAt: publishedAt.slice(0, 100),
      source: source.name
    };
  }).filter(item => item.title);
}

async function fetchFeed(source) {
  const controller = new AbortController();
  const timer = setTimeout(
    () => controller.abort(),
    REQUEST_TIMEOUT_MS
  );

  try {
    const response = await fetch(source.url, {
      signal: controller.signal,
      headers: {
        "User-Agent": "LifeGuardAI/3.0 (official-feed-reader)"
      }
    });

    if (!response.ok) {
      throw new Error(`HTTP ${response.status}`);
    }

    const xml = await response.text();

    if (!xml || xml.length > 3000000) {
      throw new Error("Empty or oversized feed response");
    }

    return {
      source: source.name,
      ok: true,
      alerts: parseFeed(xml, source)
    };
  } catch (error) {
    return {
      source: source.name,
      ok: false,
      error: error.name === "AbortError"
        ? "Request timed out"
        : error.message,
      alerts: []
    };
  } finally {
    clearTimeout(timer);
  }
}

async function getAlerts() {
  if (cache.data && Date.now() < cache.expiresAt) {
    return cache.data;
  }

  if (refreshPromise) return refreshPromise;

  refreshPromise = (async () => {
    const results = await Promise.all(FEEDS.map(fetchFeed));
    const working = results.filter(result => result.ok);

    const alerts = working
      .flatMap(result => result.alerts)
      .sort((a, b) => {
        const ta = Date.parse(a.publishedAt) || 0;
        const tb = Date.parse(b.publishedAt) || 0;
        return tb - ta;
      });

    const data = {
      status: working.length ? "ok" : "unavailable",
      checkedAt: new Date().toISOString(),
      count: alerts.length,
      alerts: alerts.slice(0, 60),
      sources: results.map(({ source, ok, error }) => ({
        source,
        ok,
        ...(error ? { error } : {})
      })),
      message: working.length
        ? "Official feeds checked. Confirm urgent warnings with the source authority."
        : "All configured feeds are currently unavailable. Visit official portals directly."
    };

    cache = {
      data,
      expiresAt: Date.now() + CACHE_MS
    };

    return data;
  })();

  try {
    return await refreshPromise;
  } finally {
    refreshPromise = null;
  }
}

const server = http.createServer(async (req, res) => {
  const origin = req.headers.origin || "";
  const url = new URL(
    req.url,
    `http://${req.headers.host || "localhost"}`
  );

  // Android local WebView may send Origin: null.
  // Allow it only for the read-only Alert Centre endpoint.
  const isLocalAppAlertsRequest =
    origin === "null" && url.pathname === "/api/alerts";

  const originAllowed =
    !origin ||
    origin === ALLOWED_ORIGIN ||
    isLocalAppAlertsRequest;

  const corsOrigin =
    origin === ALLOWED_ORIGIN
      ? ALLOWED_ORIGIN
      : isLocalAppAlertsRequest
        ? "null"
        : "";

  if (!originAllowed) {
    return send(res, 403, { error: "Origin not allowed" });
  }

  if (req.method === "OPTIONS") {
    if (url.pathname !== "/api/alerts") {
      return send(res, 403, { error: "Origin not allowed" });
    }

    res.writeHead(204, {
      "Access-Control-Allow-Origin": corsOrigin || ALLOWED_ORIGIN,
      "Access-Control-Allow-Methods": "GET, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type",
      "Access-Control-Max-Age": "86400",
      "Vary": "Origin"
    });

    return res.end();
  }

  if (req.method !== "GET") {
    return send(
      res, 405,
      { error: "Method not allowed" },
      corsOrigin
    );
  }

  if (url.pathname === "/health") {
    return send(res, 200, {
      name: "LifeGuard AI",
      status: "healthy",
      time: new Date().toISOString()
    }, corsOrigin);
  }

  if (url.pathname === "/api/status") {
    return send(res, 200, {
      name: "LifeGuard AI",
      status: "prototype",
      privacy: "No personal data is collected or stored by this server"
    }, corsOrigin);
  }

  if (url.pathname === "/api/alerts") {
    try {
      const data = await getAlerts();

      return send(
        res,
        data.status === "ok" ? 200 : 503,
        data,
        corsOrigin
      );
    } catch {
      return send(res, 503, {
        status: "unavailable",
        checkedAt: new Date().toISOString(),
        count: 0,
        alerts: [],
        message: "Alert sources could not be checked."
      }, corsOrigin);
    }
  }

  return send(
    res, 404,
    { error: "Not found" },
    corsOrigin
  );
});

server.listen(PORT, "0.0.0.0", () => {
  console.log(
    `LifeGuard AI backend listening on port ${PORT}`
  );
});
