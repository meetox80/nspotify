import { readJson } from "../util/bytes.js";

const SPOTIFY_URLS = ["https://*.spotify.com/*", "wss://*.spotify.com/*"];
const WEB_PLAYER_ASSETS = ["https://open.spotifycdn.com/cdn/build/web-player/*"];
const DEVICE_REGISTRATION = ["https://*.spotify.com/track-playback/v1/devices"];
const WEB_PLAYER_SCRIPT = /\/web-player\.[0-9a-f]+\.js$/;
const WEB_ORIGIN = "https://open.spotify.com";
const BROWSER_HEADERS = new Set(["origin", "referer", "user-agent"]);

const fromPage = (details) => details.tabId >= 0;

const asWebPlayer = (requestHeaders, userAgent) => [
  ...requestHeaders.filter(({ name }) => !BROWSER_HEADERS.has(name.toLowerCase())),
  { name: "Origin", value: WEB_ORIGIN },
  { name: "Referer", value: `${WEB_ORIGIN}/` },
  { name: "User-Agent", value: userAgent },
];

const observeHeaders = ({ credentials, onFreshToken }) =>
  browser.webRequest.onBeforeSendHeaders.addListener(
    (details) => {
      if (!fromPage(details)) return { requestHeaders: asWebPlayer(details.requestHeaders, credentials.userAgent) };
      if (credentials.observe(details.requestHeaders)) onFreshToken();
      return {};
    },
    { urls: SPOTIFY_URLS },
    ["blocking", "requestHeaders"],
  );

const observeWebPlayer = ({ webPlayer }) =>
  browser.webRequest.onBeforeRequest.addListener(
    ({ url }) => {
      if (WEB_PLAYER_SCRIPT.test(url)) webPlayer.set(url);
    },
    { urls: WEB_PLAYER_ASSETS },
  );

const observeDevice = ({ onDevice }) =>
  browser.webRequest.onBeforeRequest.addListener(
    (details) => {
      if (!fromPage(details)) return;
      const chunks = (details.requestBody?.raw ?? []).map((part) => part.bytes).filter(Boolean);
      if (!chunks.length) return;
      readJson(chunks)
        .then((body) => {
          if (body.device?.device_id) onDevice(body.device.device_id);
        })
        .catch((error) => console.warn("device registration", error));
    },
    { urls: DEVICE_REGISTRATION },
    ["requestBody"],
  );

export const observeTraffic = (handlers) => {
  observeHeaders(handlers);
  observeWebPlayer(handlers);
  observeDevice(handlers);
};
