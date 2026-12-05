"use strict";

const http = require("node:http");

const PORT = Number(process.env.PORT) || 3000;
const ALLOWED_ORIGIN = "https://garjevitthal.github.io";

const FEEDS = [
  {
    name: "NDMA SACHET",
    url: "https://sachet.ndma.gov.in/cap_public_website/rss/rss_india.xml"
  },
  {
    name: "IMD",
    url: "https://cap-sources.s3.amazonaws.com/in-imd-en/rss.xml"
  }
];

let cachedAlerts = [];
let lastFetch = 0;
let cacheBusy = false;
const CACHE_MS = 60 * 1000;

function decodeXml(value = "") {
  return value
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/<[^>]*>/g, " ")
    .replace(/&amp;/g, "&")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/\s+/g, " ")
    .trim();
}

function readTag(block, names) {
  for (const name of names) {
    const match = block.match(
      new RegExp("<" + name + "\\b[^>]*>([\\s\\S]*?)</" + name + ">", "i")
    );
    if (match) return decodeXml(match[1]);
  }
  return "";
}

function parseFeed(xml, source) {
  const blocks = xml.match(/<(item|entry)\b[\s\S]*?<\/\1>/gi) || [];

  return blocks.slice(0, 40).map((block, index) => {
    let link = readTag(block, ["link"]);
    if (!link) {
      const attr = block.match(/<link[^>]+href=["']([^"']+)["']/i);
      if (attr) link = attr[1];
    }

    const title = readTag(block, ["title"]) || "Official safety update";
    const description = readTag(block, ["description", "summary", "content"]);
    const date = readTag(block, ["pubDate", "published", "updated"]);
    const id = readTag(block, ["guid", "id"]) || link || source + "-" + index;

    return {
      id: String(id).slice(0, 500),
      title: title.slice(0, 300),
      description: description.slice(0, 700),
      date: date.slice(0, 100),
      link: link.slice(0, 1000),
      source
    };
  });
}

async function loadFeed(feed) {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 9000);

  try {
    const response = await fetch(feed.url, {
      signal: controller.signal,
      headers: { "User-Agent": "LifeGuardAI/3.0 safety-feed-reader" }
    });

    if (!response.ok) throw new Error("Feed HTTP " + response.status);

    const xml = await response.text();
    return parseFeed(xml, feed.name);
  } finally {
    clearTimeout(timeout);
  }
}

async function refreshAlerts() {
  if (Date.now() - lastFetch < CACHE_MS) return cachedAlerts;
  if (cacheBusy) return cachedAlerts;

  cacheBusy = true;
  try {
    const results = await Promise.allSettled(FEEDS.map(loadFeed));
    const combined = [];

    for (const result of results) {
      if (result.status === "fulfilled") {
        combined.push(...result.value);
      }
    }

    cachedAlerts = combined
      .sort((a, b) => Date.parse(b.date || 0) - Date.parse(a.date || 0))
      .slice(0, 60);

    lastFetch = Date.now();
    return cachedAlerts;
  } finally {
    cacheBusy = false;
  }
}

const server = http.createServer(async (req, res) => {
  const origin = req.headers.origin;

  if (origin === ALLOWED_ORIGIN) {
    res.setHeader("Access-Control-Allow-Origin", ALLOWED_ORIGIN);
  }

  res.setHeader("Vary", "Origin");
  res.setHeader("X-Content-Type-Options", "nosniff");
  res.setHeader("X-Frame-Options", "DENY");
  res.setHeader("Referrer-Policy", "no-referrer");
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Content-Type", "application/json; charset=utf-8");

  if (req.method !== "GET" && req.method !== "HEAD") {
    res.writeHead(405, { Allow: "GET, HEAD" });
    return res.end(JSON.stringify({ error: "Method not allowed" }));
  }

  const pathname = new URL(req.url, "http://localhost").pathname;

  if (pathname === "/health") {
    res.writeHead(200);
    return res.end(JSON.stringify({ status: "ok" }));
  }

  if (pathname === "/api/status") {
    res.writeHead(200);
    return res.end(JSON.stringify({
      name: "LifeGuard AI",
      status: "prototype",
      privacy: "No personal data is collected or stored by this server"
    }));
  }

  if (pathname === "/api/alerts") {
    try {
      const alerts = await refreshAlerts();
      res.writeHead(200);
      return res.end(JSON.stringify({
        status: "ok",
        checkedAt: new Date().toISOString(),
        count: alerts.length,
        alerts,
        message: alerts.length
          ? "Official RSS feeds checked. Verify urgent instructions with the issuing authority."
          : "No feed items were returned. Check official alert websites directly."
      }));
    } catch (error) {
      res.writeHead(503);
      return res.end(JSON.stringify({
        status: "unavailable",
        alerts: [],
        message: "Official feeds are temporarily unavailable."
      }));
    }
  }

  res.writeHead(404);
  return res.end(JSON.stringify({ error: "Not found" }));
});

server.listen(PORT, "0.0.0.0", () => {
  console.log("LifeGuard AI backend listening on port " + PORT);
});
