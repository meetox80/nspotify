import { afterEach, beforeEach, describe, expect, spyOn, test } from "bun:test";
import { gzipSync } from "node:zlib";
import { createBridge } from "../../app/src/main/assets/bridge/background/bridge.js";
import { cluster } from "./support/fixtures.js";
import { createNetwork, reply } from "./support/network.js";
import { FakeSocket, createFakeBrowser, installDomParser } from "./support/platform.js";

const WEB_SCRIPT = "https://open.spotifycdn.com/cdn/build/web-player/web-player.abcdef0123.js";
const PATHFINDER = "https://api-partner.spotify.com/pathfinder/v2/query";
const RESOLVER = "https://apresolve.spotify.com/?type=dealer&type=spclient";
const SPCLIENT = "https://spclient.example";
const PAGE = { tabId: 3, url: "https://open.spotify.com/" };
const hashOf = (operation) => Buffer.from(operation).toString("hex").padEnd(64, "0");

const METHODS = [
  "addToPlaylist",
  "block",
  "categories",
  "category",
  "connections",
  "createPlaylist",
  "credits",
  "deletePlaylist",
  "discography",
  "editPlaylist",
  "editablePlaylists",
  "enqueue",
  "equalizer",
  "equalizerState",
  "form",
  "home",
  "library",
  "like",
  "lyrics",
  "moveInPlaylist",
  "next",
  "open",
  "pause",
  "pin",
  "play",
  "playHere",
  "playNext",
  "playlistDescription",
  "playlistState",
  "previous",
  "profile",
  "radio",
  "refresh",
  "releases",
  "removeFromPlaylist",
  "repeat",
  "resume",
  "search",
  "seek",
  "setPrivate",
  "setPublished",
  "shuffle",
  "skipTo",
  "sounding",
  "transfer",
  "unqueue",
  "unqueueMany",
  "volume",
  "watch",
].sort();

const until = async (condition, label = "condition") => {
  for (let attempt = 0; attempt < 500; attempt++) {
    if (condition()) return;
    await new Promise((resolve) => setTimeout(resolve, 2));
  }
  throw new Error(`Timed out waiting for ${label}`);
};

describe("bridge", () => {
  const originals = {};
  let fake;
  let network;
  let sockets;
  let answers;
  let bridge;
  let state;

  const route = (request) => {
    const { url, method, body } = request;
    if (url === RESOLVER) return reply.json({ dealer: ["dealer.example:443"], spclient: ["spclient.example:443"] });
    if (url === WEB_SCRIPT) {
      return reply.text(Object.keys(answers).map((operation) => `n.f("${operation}","query","${hashOf(operation)}",null);`).join(""));
    }
    if (url === PATHFINDER) {
      const answer = answers[body.operationName];
      if (!answer) return reply.json({ errors: [{ message: `no answer for ${body.operationName}` }] });
      return reply.json({ data: typeof answer === "function" ? answer(body.variables) : answer });
    }
    if (url.startsWith(`${SPCLIENT}/connect-state/v1/devices/hobs_`) && method === "PUT") return reply.json(state.registration);
    if (url.includes("/player/command/")) {
      if (state.commandStatus !== 200) return reply.empty(state.commandStatus);
      return reply.json({});
    }
    if (url.includes("/collection/v2/paging")) return reply.json({ items: [] });
    return null;
  };

  beforeEach(() => {
    for (const key of ["browser", "fetch", "WebSocket", "DOMParser"]) originals[key] = globalThis[key];
    installDomParser();
    fake = createFakeBrowser();
    sockets = [];
    state = { registration: cluster(), commandStatus: 200 };
    answers = {
      profileAttributes: { me: { profile: { username: "me_user" } } },
      decorateContextTracks: ({ uris }) => ({ tracks: uris.map((uri) => ({ uri, name: `Song ${uri.slice(-2)}`, artists: { items: [] } })) }),
      areEntitiesInLibrary: ({ uris }) => ({ lookup: uris.map(() => [{ data: { saved: true } }]) }),
    };
    network = createNetwork(route);
    globalThis.browser = fake.browser;
    globalThis.fetch = network.fetch;
    globalThis.WebSocket = class extends FakeSocket {
      constructor(url) {
        super(url);
        sockets.push(this);
      }
    };
    bridge = createBridge(fake.port);
  });

  afterEach(() => {
    for (const [key, value] of Object.entries(originals)) {
      if (value === undefined) delete globalThis[key];
      else globalThis[key] = value;
    }
  });

  const start = () => {
    bridge.start();
    fake.requestListener("web-player")({ url: WEB_SCRIPT });
  };

  const pageSignsIn = (token = "tok") =>
    fake.hooks.sendHeaders({
      ...PAGE,
      requestHeaders: [
        { name: "Authorization", value: `Bearer ${token}` },
        { name: "client-token", value: "ct" },
      ],
    });

  const call = async (method, params) => {
    const id = fake.messages.length + 1000;
    await fake.host({ id, method, params });
    return fake.messages.findLast((message) => message.id === id);
  };

  const quiet = async (action) => {
    const warn = spyOn(console, "warn").mockImplementation(() => {});
    try {
      return await action();
    } finally {
      warn.mockRestore();
    }
  };

  const registerDevice = async (id = "web-dev") => {
    const seen = fake.events("ready").length;
    const bytes = new TextEncoder().encode(JSON.stringify({ device: { device_id: id } }));
    fake.requestListener("track-playback")({ ...PAGE, requestBody: { raw: [{ bytes }] } });
    await until(() => fake.events("ready").length === seen + 1, "the ready event");
  };

  const connectDealer = async () => {
    start();
    await registerDevice();
    pageSignsIn();
    await until(() => sockets.length === 1, "the dealer socket");
    await sockets[0].receive({ headers: { "Spotify-Connection-Id": "conn-1" } });
  };

  test("serves exactly the methods the app calls", () => {
    expect(bridge.router.names().slice().sort()).toEqual(METHODS);
  });

  test("announces a signed-in session on start", async () => {
    start();
    await until(() => fake.events("session").length === 1, "the session event");
    expect(fake.events("session")).toEqual([{ event: "session", signedIn: true }]);
    expect(sockets).toHaveLength(0);
  });

  test("announces a signed-out session and stays offline", async () => {
    delete fake.cookies.sp_dc;
    start();
    await until(() => fake.events("session").length === 1, "the session event");
    expect(fake.events("session")).toEqual([{ event: "session", signedIn: false }]);
    pageSignsIn();
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(sockets).toHaveLength(0);
  });

  test("follows sign-in cookie changes only", async () => {
    start();
    await until(() => fake.events("session").length === 1);
    delete fake.cookies.sp_dc;
    fake.hooks.cookieChanged[0]({ cookie: { name: "other" } });
    fake.hooks.cookieChanged[0]({ cookie: { name: "sp_dc" } });
    await until(() => fake.events("session").length === 2, "the second session event");
    expect(fake.events("session")[1].signedIn).toBe(false);
  });

  test("connects, registers and publishes the player once the page shows a token", async () => {
    await connectDealer();
    await until(() => fake.events("player").length === 1, "the player event");
    expect(sockets[0].url).toBe("wss://dealer.example:443/?access_token=tok");
    const [player] = fake.events("player");
    expect(player).toMatchObject({
      playing: true,
      shuffle: true,
      repeat: "context",
      context: "spotify:album:al1",
      device: "Web Player",
      local: true,
    });
    expect(fake.events("now")).toEqual([
      { event: "now", uri: "spotify:track:t1", playing: true, position: expect.any(Number), duration: 200000 },
    ]);
    expect(player.track).toMatchObject({ uri: "spotify:track:t1", title: "Song t1", liked: true });
    expect(player.queue.map((entry) => entry.uri)).toEqual(["spotify:track:t2", "spotify:track:t3", "spotify:episode:e9"]);
  });

  test("copies page headers onto API calls and gives extension requests web player identity", async () => {
    start();
    const page = await pageSignsIn();
    expect(page).toEqual({});
    await until(() => sockets.length === 1);
    answers.libraryV3 = { me: { libraryV3: { items: [], totalCount: 0 } } };
    await call("library", {});
    const extension = fake.hooks.sendHeaders({
      tabId: -1,
      requestHeaders: [
        { name: "Origin", value: "moz-extension://x" },
        { name: "Referer", value: "moz-extension://x/" },
        { name: "user-agent", value: "Gecko" },
        { name: "Authorization", value: "Bearer tok" },
      ],
    });
    expect(extension.requestHeaders).toEqual([
      { name: "Authorization", value: "Bearer tok" },
      { name: "Origin", value: "https://open.spotify.com" },
      { name: "Referer", value: "https://open.spotify.com/" },
      { name: "User-Agent", value: navigator.userAgent },
    ]);
    const api = network.requests.findLast((request) => request.body?.operationName === "libraryV3");
    expect(api.headers).toMatchObject({ authorization: "Bearer tok", "client-token": "ct" });
  });

  test("uses the page's user agent for extension requests once it is known", async () => {
    start();
    fake.hooks.sendHeaders({
      ...PAGE,
      requestHeaders: [
        { name: "Authorization", value: "Bearer tok" },
        { name: "User-Agent", value: "Page/1.0" },
      ],
    });
    const extension = fake.hooks.sendHeaders({ tabId: -1, requestHeaders: [] });
    expect(extension.requestHeaders.at(-1)).toEqual({ name: "User-Agent", value: "Page/1.0" });
  });

  test("reads the web player device from registration requests", async () => {
    start();
    const register = fake.requestListener("track-playback");
    const body = (value) => ({ ...PAGE, requestBody: { raw: [{ bytes: value }] } });
    register({ tabId: -1, requestBody: { raw: [{ bytes: new TextEncoder().encode('{"device":{"device_id":"ignored"}}') }] } });
    register({ ...PAGE });
    register(body(new TextEncoder().encode('{"device":{}}')));
    register(body(new TextEncoder().encode('{"device":{"device_id":"plain-dev"}}')));
    await until(() => fake.events("ready").length === 1, "the ready event");
    register(body(gzipSync('{"device":{"device_id":"packed-dev"}}')));
    await until(() => fake.events("ready").length === 2, "the second ready event");
    expect(fake.events("ready")).toEqual([{ event: "ready" }, { event: "ready" }]);
  });

  test("finds hashes in the web player bundle the page loads", async () => {
    start();
    pageSignsIn();
    answers.libraryV3 = { me: { libraryV3: { items: [], totalCount: 0 } } };
    const library = await call("library", {});
    expect(library.result).toMatchObject({ items: [], total: 0 });
    const query = network.requests.findLast((request) => request.body?.operationName === "libraryV3");
    expect(query.body.extensions.persistedQuery.sha256Hash).toBe(hashOf("libraryV3"));
  });

  test("sends playback commands to the active device", async () => {
    await connectDealer();
    await until(() => fake.events("player").length === 1);
    expect(await call("pause")).toMatchObject({ result: {} });
    expect(await call("seek", { position: 1234.6 })).toMatchObject({ result: {} });
    expect(await call("repeat", { mode: "track" })).toMatchObject({ result: {} });
    const commands = network.requests.filter((request) => request.url.includes("/player/command/")).map((request) => request.body.command);
    expect(commands).toEqual([
      { endpoint: "pause" },
      { endpoint: "seek_to", value: 1235 },
      { endpoint: "set_repeating_context", value: true },
      { endpoint: "set_repeating_track", value: true },
    ]);
  });

  test("answers failures with the error text and keeps serving", async () => {
    await quiet(async () => {
      start();
      expect(await call("nothingLikeThis")).toEqual({ id: expect.any(Number), error: "Unknown bridge method nothingLikeThis" });
      expect(await call("equalizerState")).toMatchObject({ result: {} });
    });
  });

  test("a rejected token tells the app the session expired", async () => {
    await connectDealer();
    state.commandStatus = 401;
    const reply = await quiet(() => call("pause"));
    expect(reply.error).toBe("Session expired, reconnecting");
    expect(fake.events("expired")).toEqual([{ event: "expired" }]);
  });

  test("stores the equalizer in extension storage for the page scripts", async () => {
    start();
    const settings = { enabled: true, bands: [1, 2, 3], headroom: 0.8 };
    expect(await call("equalizer", settings)).toMatchObject({ result: {} });
    expect(fake.storage.get("equalizer")).toEqual(settings);
    expect((await call("equalizerState")).result).toEqual(settings);
  });

  test("relays the login form between the page and the app", async () => {
    start();
    const listeners = { message: [], disconnect: [] };
    const sent = [];
    const port = {
      name: "form",
      onMessage: { addListener: (listener) => listeners.message.push(listener) },
      onDisconnect: { addListener: (listener) => listeners.disconnect.push(listener) },
      postMessage: (message) => sent.push(message),
    };
    fake.hooks.connect[0]({ ...port, name: "other" });
    expect(fake.events("form")).toEqual([]);
    fake.hooks.connect[0](port);
    listeners.message[0]({ fields: [{ name: "username" }] });
    await call("form", { values: { username: "x" }, click: "submit" });
    listeners.disconnect[0]();
    expect(fake.events("form")).toEqual([{ event: "form", fields: [{ name: "username" }] }, { event: "form", gone: true }]);
    expect(sent).toEqual([{ values: { username: "x" }, click: "submit" }]);
    expect(await call("form", { values: {} })).toMatchObject({ result: {} });
  });

  test("a replaced form page does not report the old one leaving", async () => {
    start();
    const open = () => {
      const disconnect = [];
      fake.hooks.connect[0]({
        name: "form",
        onMessage: { addListener() {} },
        onDisconnect: { addListener: (listener) => disconnect.push(listener) },
        postMessage() {},
      });
      return disconnect[0];
    };
    const first = open();
    open();
    first();
    expect(fake.events("form")).toEqual([]);
  });

  test("signing out closes the dealer and signing in reconnects", async () => {
    await connectDealer();
    await until(() => fake.events("player").length === 1);
    delete fake.cookies.sp_dc;
    fake.hooks.cookieChanged[0]({ cookie: { name: "sp_dc" } });
    await until(() => fake.events("session").some((event) => !event.signedIn), "the signed-out event");
    expect(sockets[0].closed).toBe(true);
    fake.cookies.sp_dc = "again";
    fake.hooks.cookieChanged[0]({ cookie: { name: "sp_dc" } });
    await until(() => sockets.length === 2, "a new dealer socket");
  });

  test("the app can request a fresh session and player", async () => {
    await connectDealer();
    await until(() => fake.events("player").length === 1);
    await call("refresh");
    await until(() => fake.events("player").length === 2, "the replayed player event");
    expect(fake.events("session").at(-1)).toEqual({ event: "session", signedIn: true });
  });
});
