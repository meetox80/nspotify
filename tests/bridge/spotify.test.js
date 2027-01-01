import { describe, expect, test } from "bun:test";
import { HashCatalog } from "../../app/src/main/assets/bridge/background/spotify/catalog.js";
import { createAccount } from "../../app/src/main/assets/bridge/background/spotify/account.js";
import { createClient } from "../../app/src/main/assets/bridge/background/spotify/client.js";
import { Credentials } from "../../app/src/main/assets/bridge/background/spotify/credentials.js";
import { createEndpoints } from "../../app/src/main/assets/bridge/background/spotify/endpoints.js";
import { extractHashes, locateChunks } from "../../app/src/main/assets/bridge/background/spotify/hashes.js";
import { createPathfinder } from "../../app/src/main/assets/bridge/background/spotify/pathfinder.js";
import {
  addItem,
  listChanges,
  newPlaylist,
  publishItem,
  removeItem,
} from "../../app/src/main/assets/bridge/background/spotify/changes.js";
import { Cell } from "../../app/src/main/assets/bridge/background/util/cell.js";
import { HttpError, NotReadyError, RateLimitedError, SessionExpiredError } from "../../app/src/main/assets/bridge/background/util/errors.js";
import { createNetwork, reply } from "./support/network.js";

const hash = (letter) => letter.repeat(64);

describe("Credentials", () => {
  const request = (...pairs) => pairs.map(([name, value]) => ({ name, value }));

  test("reports a fresh token once and remembers the page headers", () => {
    const credentials = new Credentials();
    const headers = request(["Authorization", "Bearer abc"], ["Client-Token", "ct"], ["User-Agent", "UA/1"], ["x-other", "no"]);
    expect(credentials.observe(headers)).toBe(true);
    expect(credentials.observe(headers)).toBe(false);
    expect(credentials.bearer).toBe("Bearer abc");
    expect(credentials.accessToken).toBe("abc");
    expect(credentials.userAgent).toBe("UA/1");
    expect(credentials.headers()).toEqual({ authorization: "Bearer abc", "client-token": "ct" });
  });

  test("ignores requests without a bearer token", () => {
    const credentials = new Credentials();
    expect(credentials.observe(request(["authorization", "Basic abc"], ["client-token", "ct"]))).toBe(false);
    expect(credentials.observe(request(["client-token", "ct"]))).toBe(false);
    expect(credentials.bearer).toBeNull();
    expect(credentials.headers()).toEqual({});
  });

  test("treats the same token as fresh again after a revoke", () => {
    const credentials = new Credentials();
    const headers = request(["authorization", "Bearer abc"]);
    credentials.observe(headers);
    credentials.revoke();
    expect(credentials.bearer).toBeNull();
    expect(credentials.headers()).toEqual({});
    expect(credentials.observe(headers)).toBe(true);
  });

  test("keeps earlier page headers when a later request omits them", () => {
    const credentials = new Credentials();
    credentials.observe(request(["authorization", "Bearer one"], ["app-platform", "WebPlayer"]));
    credentials.observe(request(["authorization", "Bearer two"]));
    expect(credentials.headers()).toEqual({ authorization: "Bearer two", "app-platform": "WebPlayer" });
  });

  test("falls back to the extension user agent", () => {
    expect(new Credentials().userAgent).toBe(navigator.userAgent);
  });

  test("ready waits for the first token", async () => {
    const credentials = new Credentials();
    const waiting = credentials.ready(1000, "never");
    credentials.observe(request(["authorization", "Bearer abc"]));
    expect(await waiting).toBe("Bearer abc");
  });
});

describe("client", () => {
  const signedIn = () => {
    const credentials = new Credentials();
    credentials.observe([
      { name: "authorization", value: "Bearer abc" },
      { name: "client-token", value: "ct" },
    ]);
    return credentials;
  };

  test("posts JSON with defaults, extra and page headers in that precedence", async () => {
    const network = createNetwork(() => reply.json({ ok: true }));
    const client = createClient({ credentials: signedIn(), onExpired() {}, fetch: network.fetch });
    const answer = await client.post("https://x.example/a", { hello: "world" }, { "content-type": "application/json", "x-extra": "1" });
    expect(answer).toEqual({ ok: true });
    expect(network.requests[0]).toEqual({
      url: "https://x.example/a",
      method: "POST",
      headers: {
        accept: "application/json",
        "content-type": "application/json",
        "x-extra": "1",
        authorization: "Bearer abc",
        "client-token": "ct",
      },
      body: { hello: "world" },
    });
  });

  test("get sends no body and put uses PUT", async () => {
    const network = createNetwork(() => reply.json({}));
    const client = createClient({ credentials: signedIn(), onExpired() {}, fetch: network.fetch });
    await client.get("https://x.example/g");
    await client.put("https://x.example/p", { volume: 1 });
    expect(network.requests.map(({ method, body }) => [method, body])).toEqual([["GET", undefined], ["PUT", { volume: 1 }]]);
  });

  test("answers null when the response is not JSON", async () => {
    const client = createClient({ credentials: signedIn(), onExpired() {}, fetch: createNetwork(() => reply.empty()).fetch });
    expect(await client.post("https://x.example/a", {})).toBeNull();
  });

  test("a 401 revokes the token, announces expiry and throws", async () => {
    const credentials = signedIn();
    let expired = 0;
    const client = createClient({ credentials, onExpired: () => expired++, fetch: createNetwork(() => reply.empty(401)).fetch });
    await expect(client.get("https://x.example/a")).rejects.toBeInstanceOf(SessionExpiredError);
    expect(expired).toBe(1);
    expect(credentials.bearer).toBeNull();
  });

  test("a 429 and other failures keep their own message", async () => {
    const limited = createClient({ credentials: signedIn(), onExpired() {}, fetch: createNetwork(() => reply.empty(429)).fetch });
    await expect(limited.get("https://x.example/a")).rejects.toBeInstanceOf(RateLimitedError);
    const broken = createClient({ credentials: signedIn(), onExpired() {}, fetch: createNetwork(() => reply.empty(503)).fetch });
    const error = await broken.get("https://x.example/a").catch((failure) => failure);
    expect(error).toBeInstanceOf(HttpError);
    expect([error.status, error.message]).toEqual([503, "Spotify returned 503"]);
  });

  test("gives up when Spotify never produces a token", async () => {
    const network = createNetwork(() => reply.json({}));
    const client = createClient({ credentials: new Credentials(), onExpired() {}, fetch: network.fetch, readyTimeout: 5 });
    const error = await client.get("https://x.example/a").catch((failure) => failure);
    expect(error).toBeInstanceOf(NotReadyError);
    expect(error.message).toBe("Spotify isn't ready yet");
    expect(network.requests).toHaveLength(0);
  });
});

describe("hash discovery", () => {
  test("extractHashes reads queries and mutations", () => {
    const source = `n.f("home","query","${hash("a")}",null);n.f("addToLibrary","mutation","${hash("b")}",null);n.f("bad","query","short")`;
    expect(extractHashes(source)).toEqual([["home", hash("a")], ["addToLibrary", hash("b")]]);
  });

  test("locateChunks pairs chunk names with their revisions", () => {
    const loader = 'u.u=e=>({101:"xpui-routes-search",202:"vendor"}[e]||e)+"."+{101:"aaaa",202:"bbbb",303:"cccc"}[e]+".js"';
    expect(locateChunks(`prefix;${loader};suffix`, "https://cdn.example/web/")).toEqual([
      { name: "xpui-routes-search", url: "https://cdn.example/web/xpui-routes-search.aaaa.js" },
      { name: "vendor", url: "https://cdn.example/web/vendor.bbbb.js" },
      { name: "303", url: "https://cdn.example/web/303.cccc.js" },
    ]);
  });

  test("locateChunks gives up on unfamiliar bundles", () => {
    expect(locateChunks("nothing here", "https://cdn.example/")).toEqual([]);
    expect(locateChunks('u.u=e=>({1:"only"}[e])+".js"', "https://cdn.example/")).toEqual([]);
  });
});

describe("HashCatalog", () => {
  const SCRIPT = "https://cdn.example/web-player/web-player.abc123.js";
  const loader = 'u.u=e=>({1:"xpui-routes-search",2:"vendor"}[e]||e)+"."+{1:"r1",2:"r2"}[e]+".js"';

  const bundles = () => ({
    [SCRIPT]: `n.f("main","query","${hash("a")}",null);${loader}`,
    "https://cdn.example/web-player/xpui-routes-search.r1.js": `n.f("likely","query","${hash("b")}",null)`,
    "https://cdn.example/web-player/vendor.r2.js": `n.f("other","query","${hash("c")}",null)`,
  });

  const setup = ({ files = bundles(), stored } = {}) => {
    const network = createNetwork(({ url }) => (url in files ? reply.text(files[url]) : reply.empty(404)));
    const saved = new Map(stored ? [["hashes", stored]] : []);
    const store = { get: async (key) => saved.get(key), set: async (key, value) => saved.set(key, value) };
    const webPlayer = new Cell(SCRIPT);
    const catalog = new HashCatalog({ webPlayer, store, fetch: network.fetch });
    return { catalog, network, saved, webPlayer };
  };

  const fetched = (network) => network.requests.map((request) => request.url.split("/").pop());

  test("finds operations in the main bundle without downloading chunks", async () => {
    const { catalog, network } = setup();
    expect(await catalog.find("main")).toBe(hash("a"));
    expect(fetched(network)).toEqual(["web-player.abc123.js"]);
  });

  test("searches likely route chunks before the rest", async () => {
    const { catalog, network } = setup();
    expect(await catalog.find("likely")).toBe(hash("b"));
    expect(fetched(network)).toEqual(["web-player.abc123.js", "xpui-routes-search.r1.js"]);
    network.clear();
    expect(await catalog.find("other")).toBe(hash("c"));
    expect(fetched(network)).toEqual(["web-player.abc123.js", "xpui-routes-search.r1.js", "vendor.r2.js"]);
  });

  test("serves known operations without any request", async () => {
    const { catalog, network } = setup();
    await catalog.find("main");
    network.clear();
    expect(await catalog.find("main")).toBe(hash("a"));
    expect(network.requests).toHaveLength(0);
  });

  test("remembers operations that do not exist", async () => {
    const { catalog, network } = setup();
    await expect(catalog.find("gone")).rejects.toThrow("Spotify no longer offers gone");
    expect(network.requests).toHaveLength(3);
    network.clear();
    await expect(catalog.find("gone")).rejects.toThrow("Spotify no longer offers gone");
    expect(network.requests).toHaveLength(0);
  });

  test("persists what it learned and reuses it for the same script", async () => {
    const first = setup();
    await first.catalog.find("main");
    expect(first.saved.get("hashes")).toEqual({ script: SCRIPT, values: { main: hash("a") } });
    const second = setup({ stored: first.saved.get("hashes") });
    expect(await second.catalog.find("main")).toBe(hash("a"));
    expect(second.network.requests).toHaveLength(0);
  });

  test("discards stored hashes that belong to another script", async () => {
    const { catalog, network } = setup({ stored: { script: "https://cdn.example/web-player/web-player.old.js", values: { main: hash("z") } } });
    expect(await catalog.find("main")).toBe(hash("a"));
    expect(fetched(network)).toEqual(["web-player.abc123.js"]);
  });

  test("starts over when the web player is redeployed", async () => {
    const files = bundles();
    const { catalog, network, webPlayer } = setup({ files });
    await catalog.find("main");
    const next = "https://cdn.example/web-player/web-player.def456.js";
    files[next] = `n.f("main","query","${hash("d")}",null)`;
    webPlayer.set(next);
    network.clear();
    expect(await catalog.find("main")).toBe(hash("d"));
    expect(fetched(network)).toEqual(["web-player.def456.js"]);
  });

  test("concurrent lookups share one scan", async () => {
    const { catalog, network } = setup();
    const answers = await Promise.all([catalog.find("likely"), catalog.find("likely"), catalog.find("main")]);
    expect(answers).toEqual([hash("b"), hash("b"), hash("a")]);
    expect(fetched(network).filter((name) => name === "web-player.abc123.js")).toHaveLength(1);
  });

  test("retries after the main bundle fails to load", async () => {
    const files = {};
    const { catalog, network } = setup({ files });
    await expect(catalog.find("main")).rejects.toBeInstanceOf(HttpError);
    Object.assign(files, bundles());
    network.clear();
    expect(await catalog.find("main")).toBe(hash("a"));
  });

  test("waits for the web player script to appear", async () => {
    const network = createNetwork(({ url }) => reply.text(`n.f("main","query","${hash("a")}",null)`));
    const webPlayer = new Cell();
    const catalog = new HashCatalog({ webPlayer, store: { get: async () => undefined, set: async () => {} }, fetch: network.fetch });
    const pending = catalog.find("main");
    webPlayer.set(SCRIPT);
    expect(await pending).toBe(hash("a"));
  });
});

describe("pathfinder", () => {
  test("posts a persisted query and unwraps the data", async () => {
    const network = createNetwork(() => reply.json({ data: { home: 1 } }));
    const credentials = new Credentials();
    credentials.observe([{ name: "authorization", value: "Bearer abc" }]);
    const client = createClient({ credentials, onExpired() {}, fetch: network.fetch });
    const query = createPathfinder({ client, hashes: { find: async (operation) => hash(operation[0]) } });
    expect(await query("home", { a: 1 })).toEqual({ home: 1 });
    expect(network.requests[0].url).toBe("https://api-partner.spotify.com/pathfinder/v2/query");
    expect(network.requests[0].body).toEqual({
      variables: { a: 1 },
      operationName: "home",
      extensions: { persistedQuery: { version: 1, sha256Hash: hash("h") } },
    });
  });

  test("surfaces the first GraphQL error", async () => {
    const client = { post: async () => ({ errors: [{ message: "Boom" }, { message: "Later" }] }) };
    const query = createPathfinder({ client, hashes: { find: async () => hash("a") } });
    await expect(query("home", {})).rejects.toThrow("Boom");
  });

  test("explains empty answers", async () => {
    const query = createPathfinder({ client: { post: async () => null }, hashes: { find: async () => hash("a") } });
    await expect(query("home", {})).rejects.toThrow("Empty answer from Spotify");
  });
});

describe("account", () => {
  test("looks the username up once", async () => {
    let calls = 0;
    const account = createAccount({
      query: async () => {
        calls++;
        return { me: { profile: { username: "me_user" } } };
      },
    });
    expect(await Promise.all([account.username(), account.username()])).toEqual(["me_user", "me_user"]);
    expect(await account.username()).toBe("me_user");
    expect(calls).toBe(1);
  });

  test("does not cache failures", async () => {
    let calls = 0;
    const account = createAccount({
      query: async () => {
        if (++calls === 1) throw new Error("offline");
        return { me: { profile: { username: "me_user" } } };
      },
    });
    await expect(account.username()).rejects.toThrow("offline");
    expect(await account.username()).toBe("me_user");
  });

  test("forget makes the next call ask again", async () => {
    let calls = 0;
    const account = createAccount({ query: async () => ({ me: { profile: { username: `user${++calls}` } } }) });
    expect(await account.username()).toBe("user1");
    account.forget();
    expect(await account.username()).toBe("user2");
  });
});

describe("endpoints", () => {
  const resolver = () =>
    createNetwork(() => reply.json({ dealer: ["dealer.example:443"], spclient: ["spclient.example:443"] }));

  test("resolves the dealer and strips the port from spclient", async () => {
    const network = resolver();
    const endpoints = createEndpoints({ fetch: network.fetch });
    expect(await endpoints.refresh()).toEqual({ dealer: "dealer.example:443", spclient: "https://spclient.example" });
    expect(await endpoints.spclient()).toBe("https://spclient.example");
    expect(network.requests).toHaveLength(1);
  });

  test("spclient resolves lazily and concurrent lookups share a request", async () => {
    const network = resolver();
    const endpoints = createEndpoints({ fetch: network.fetch });
    expect(await Promise.all([endpoints.spclient(), endpoints.spclient()])).toEqual(["https://spclient.example", "https://spclient.example"]);
    expect(network.requests).toHaveLength(1);
  });

  test("refresh asks again and surfaces failures", async () => {
    let healthy = true;
    const network = createNetwork(() => (healthy ? reply.json({ dealer: ["d:443"], spclient: ["s:443"] }) : reply.empty(503)));
    const endpoints = createEndpoints({ fetch: network.fetch });
    await endpoints.refresh();
    healthy = false;
    await expect(endpoints.refresh()).rejects.toBeInstanceOf(HttpError);
    healthy = true;
    expect((await endpoints.refresh()).dealer).toBe("d:443");
    expect(network.requests).toHaveLength(3);
  });
});

describe("playlist changes", () => {
  test("wrap operations for the web player source", () => {
    expect(listChanges([{ kind: "REM" }])).toEqual({
      deltas: [{ ops: [{ kind: "REM" }], info: { source: { client: "WEBPLAYER" } } }],
      wantResultingRevisions: false,
      wantSyncResult: false,
      nonces: [],
    });
  });

  test("build add, remove and publish operations", () => {
    expect(addItem("spotify:playlist:p").add).toMatchObject({ addFirst: true, items: [{ uri: "spotify:playlist:p" }] });
    expect(removeItem("spotify:playlist:p")).toEqual({
      kind: "REM",
      rem: { itemsAsKey: true, items: [{ uri: "spotify:playlist:p" }] },
    });
    expect(publishItem("spotify:playlist:p", true).updateItemAttributes.newAttributes.values.public).toBe(true);
  });

  test("new playlists carry their name as a list attribute", () => {
    expect(newPlaylist("Road trip").ops[0].updateListAttributes.newAttributes.values).toEqual({
      name: "Road trip",
      formatAttributes: [],
      pictureSize: [],
    });
  });
});
