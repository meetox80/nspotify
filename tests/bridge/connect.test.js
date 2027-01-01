import { afterEach, describe, expect, spyOn, test } from "bun:test";
import { gzipSync } from "node:zlib";
import { Blocklist } from "../../app/src/main/assets/bridge/background/connect/blocklist.js";
import {
  currentOf,
  describeNow,
  describePlayer,
  isPlaying,
  toDeviceVolume,
  upcomingOf,
} from "../../app/src/main/assets/bridge/background/connect/cluster.js";
import { createCommands } from "../../app/src/main/assets/bridge/background/connect/commands.js";
import { Dealer, retryDelay } from "../../app/src/main/assets/bridge/background/connect/dealer.js";
import { createDetails } from "../../app/src/main/assets/bridge/background/connect/details.js";
import { createFeed } from "../../app/src/main/assets/bridge/background/connect/feed.js";
import { Presence } from "../../app/src/main/assets/bridge/background/connect/presence.js";
import { Credentials } from "../../app/src/main/assets/bridge/background/spotify/credentials.js";
import { Cell } from "../../app/src/main/assets/bridge/background/util/cell.js";
import { HttpError } from "../../app/src/main/assets/bridge/background/util/errors.js";
import { NOW, cluster, track } from "./support/fixtures.js";
import { FakeSocket, captureTimers } from "./support/platform.js";

const playing = (overrides, state) => cluster(overrides, state);

describe("cluster helpers", () => {
  test("isPlaying needs a playing, unpaused state", () => {
    expect(isPlaying(playing())).toBe(true);
    expect(isPlaying(playing({}, { is_paused: true }))).toBe(false);
    expect(isPlaying(playing({}, { is_playing: false }))).toBe(false);
    expect(isPlaying(null)).toBe(false);
    expect(isPlaying({})).toBe(false);
  });

  test("upcomingOf keeps tracks and episodes", () => {
    expect(upcomingOf(playing().player_state).map((entry) => entry.uri)).toEqual([
      "spotify:track:t2",
      "spotify:track:t3",
      "spotify:episode:e9",
    ]);
    expect(upcomingOf({})).toEqual([]);
  });

  test("currentOf ignores non-spotify uris", () => {
    expect(currentOf(playing().player_state).uri).toBe("spotify:track:t1");
    expect(currentOf({ track: { uri: "local:file" } })).toBeNull();
    expect(currentOf({})).toBeNull();
  });

  test("toDeviceVolume scales a fraction to Spotify's range", () => {
    expect([toDeviceVolume(0), toDeviceVolume(0.5), toDeviceVolume(1)]).toEqual([0, 32768, 65535]);
  });

  test("describeNow reports the track and its running position", () => {
    expect(describeNow({ cluster: playing(), now: NOW })).toEqual({
      uri: "spotify:track:t1",
      playing: true,
      position: 7000,
      duration: 200000,
    });
    expect(describeNow({ cluster: playing({}, { is_paused: true }), now: NOW }).position).toBe(5000);
    expect(describeNow({ cluster: {}, now: NOW })).toEqual({ uri: null, playing: false, position: 0, duration: 0 });
  });

  test("describePlayer summarises the cluster for the app", () => {
    const state = describePlayer({ cluster: playing(), track: { uri: "now" }, queue: [{ uri: "later" }], hereId: "web-dev", now: NOW });
    expect(state).toEqual({
      devices: [
        { id: "web-dev", name: "Web Player", kind: "computer", active: true, here: true, volume: 0.5000076295109483, adjustable: true },
        { id: "phone", name: "Phone", kind: "smartphone", active: false, here: false, volume: 1, adjustable: false },
      ],
      track: { uri: "now" },
      playing: true,
      position: 7000,
      duration: 200000,
      shuffle: true,
      repeat: "context",
      context: "spotify:album:al1",
      queue: [{ uri: "later" }],
      device: "Web Player",
      local: true,
    });
  });

  test("describePlayer freezes the position while paused", () => {
    const state = describePlayer({ cluster: playing({}, { is_paused: true }), track: null, queue: [], hereId: null, now: NOW });
    expect([state.playing, state.position]).toEqual([false, 5000]);
  });

  test("describePlayer reports repeat modes and remote playback", () => {
    const remote = describePlayer({
      cluster: playing({ active_device_id: "phone" }, { options: { repeating_track: true, repeating_context: true } }),
      track: null,
      queue: [],
      hereId: "web-dev",
      now: NOW,
    });
    expect([remote.repeat, remote.local, remote.device]).toEqual(["track", false, "Phone"]);
    const quiet = describePlayer({ cluster: playing({ active_device_id: undefined }, { options: {} }), track: null, queue: [], hereId: "x", now: NOW });
    expect([quiet.repeat, quiet.local, quiet.device, quiet.shuffle]).toEqual(["off", true, null, false]);
  });
});

describe("Dealer", () => {
  let timers = null;

  afterEach(() => timers?.restore());

  const registration = cluster();

  const setup = ({ signedIn = true, bearer = true, watched = true, refresh } = {}) => {
    const credentials = new Credentials();
    if (bearer) credentials.observe([{ name: "authorization", value: "Bearer tok/en" }]);
    const presence = new Presence();
    presence.watched = watched;
    const sockets = [];
    const puts = [];
    const dealer = new Dealer({
      credentials,
      endpoints: {
        refresh: refresh ?? (async () => ({ dealer: "dealer.example:443" })),
        spclient: async () => "https://spclient.example",
      },
      client: {
        put: async (url, body, headers) => {
          puts.push({ url, body, headers });
          return registration;
        },
      },
      session: { isSignedIn: async () => signedIn },
      presence,
      openSocket: (url) => {
        const socket = new FakeSocket(url);
        sockets.push(socket);
        return socket;
      },
    });
    const clusters = [];
    dealer.on("cluster", (value) => clusters.push(value));
    return { dealer, sockets, puts, clusters, presence };
  };

  const greet = (socket, id = "conn-1") => socket.receive({ headers: { "Spotify-Connection-Id": id } });

  test("retryDelay backs off exponentially up to a minute", () => {
    expect([1, 2, 3, 4, 5, 9].map(retryDelay)).toEqual([4000, 8000, 16000, 32000, 60000, 60000]);
  });

  test("opens one socket with the encoded access token", async () => {
    const { dealer, sockets } = setup();
    await Promise.all([dealer.connect(), dealer.connect(), dealer.connect()]);
    expect(sockets.map((socket) => socket.url)).toEqual(["wss://dealer.example:443/?access_token=tok%2Fen"]);
    expect(dealer.connected).toBe(true);
    await dealer.connect();
    expect(sockets).toHaveLength(1);
  });

  test("stays offline when signed out, without a token, or idle", async () => {
    for (const options of [{ signedIn: false }, { bearer: false }, { watched: false }]) {
      const { dealer, sockets } = setup(options);
      await dealer.connect();
      expect(sockets).toHaveLength(0);
    }
  });

  test("registers a hidden observer when the dealer greets and publishes its state", async () => {
    const { dealer, sockets, puts, clusters } = setup();
    await dealer.connect();
    await greet(sockets[0]);
    expect(puts).toHaveLength(1);
    expect(puts[0].url).toMatch(/^https:\/\/spclient\.example\/connect-state\/v1\/devices\/hobs_[0-9a-f]{40}$/);
    expect(puts[0].headers).toEqual({ "x-spotify-connection-id": "conn-1" });
    expect(puts[0].body.device.device_info.capabilities).toEqual({ can_be_player: false, hidden: true, needs_full_player_state: true });
    expect(clusters).toEqual([registration]);
    expect(dealer.cluster).toBe(registration);
  });

  test("keeps the same observer id across reconnects", async () => {
    timers = captureTimers();
    const { dealer, sockets, puts } = setup();
    await dealer.connect();
    await greet(sockets[0]);
    sockets[0].onclose();
    await timers.timeouts[0].callback();
    await greet(sockets[1], "conn-2");
    expect(puts[1].url).toBe(puts[0].url);
  });

  test("announces open once the socket exists", async () => {
    const { dealer, sockets } = setup();
    let opened = 0;
    dealer.on("open", () => opened++);
    await dealer.connect();
    expect([opened, sockets.length]).toEqual([1, 1]);
  });

  test("publishes pushed clusters, plain or compressed", async () => {
    const { dealer, sockets, clusters } = setup();
    await dealer.connect();
    const plain = cluster({}, { playback_id: "plain" });
    const packed = cluster({}, { playback_id: "packed" });
    await sockets[0].receive({ uri: "hm://connect-state/v1/cluster/x", payloads: [{ cluster: plain }] });
    await sockets[0].receive({
      uri: "hm://connect-state/v1/cluster",
      payloads: [gzipSync(JSON.stringify({ cluster: packed })).toString("base64")],
    });
    expect(clusters.map((value) => value.player_state.playback_id)).toEqual(["plain", "packed"]);
    expect(dealer.cluster).toBe(clusters[1]);
  });

  test("ignores other topics and payloads without a cluster", async () => {
    const { dealer, sockets, clusters } = setup();
    await dealer.connect();
    await sockets[0].receive({ uri: "hm://other/topic", payloads: [{ cluster: cluster() }] });
    await sockets[0].receive({ uri: "hm://connect-state/v1/cluster", payloads: [{}] });
    await sockets[0].receive({ uri: "hm://connect-state/v1/cluster" });
    expect(clusters).toEqual([]);
  });

  test("survives malformed frames and failing listeners", async () => {
    const warn = spyOn(console, "warn").mockImplementation(() => {});
    const { dealer, sockets } = setup();
    dealer.on("cluster", () => {
      throw new Error("listener broke");
    });
    await dealer.connect();
    await sockets[0].receive("not json");
    await sockets[0].receive({ uri: "hm://connect-state/v1/cluster", payloads: [{ cluster: cluster() }] });
    expect(warn).toHaveBeenCalledTimes(2);
    warn.mockRestore();
  });

  test("rest closes the socket but keeps the last cluster", async () => {
    const { dealer, sockets } = setup();
    await dealer.connect();
    await sockets[0].receive({ uri: "hm://connect-state/v1/cluster", payloads: [{ cluster: cluster() }] });
    dealer.rest();
    expect(sockets[0].closed).toBe(true);
    expect(sockets[0].onclose).toBeNull();
    expect(dealer.connected).toBe(false);
    expect(dealer.cluster).not.toBeNull();
  });

  test("close also forgets the cluster", async () => {
    const { dealer, sockets } = setup();
    await dealer.connect();
    await sockets[0].receive({ uri: "hm://connect-state/v1/cluster", payloads: [{ cluster: cluster() }] });
    dealer.close();
    expect(dealer.cluster).toBeNull();
  });

  test("a teardown while connecting prevents the socket from opening", async () => {
    const gate = Promise.withResolvers();
    const { dealer, sockets } = setup({ refresh: () => gate.promise });
    const connecting = dealer.connect();
    dealer.close();
    gate.resolve({ dealer: "dealer.example:443" });
    await connecting;
    expect(sockets).toHaveLength(0);
    expect(dealer.connected).toBe(false);
  });

  test("pings every thirty seconds while the socket is open", async () => {
    timers = captureTimers();
    const { dealer, sockets } = setup();
    await dealer.connect();
    expect(timers.intervals.map((interval) => interval.delay)).toEqual([30000]);
    timers.intervals[0].callback();
    sockets[0].readyState = 3;
    timers.intervals[0].callback();
    expect(sockets[0].sent).toEqual(['{"type":"ping"}']);
  });

  test("reconnects with growing delays and starts over after a successful registration", async () => {
    timers = captureTimers();
    const { dealer, sockets } = setup();
    await dealer.connect();
    sockets[0].onclose();
    expect(timers.timeouts.map((timeout) => timeout.delay)).toEqual([4000]);
    await timers.timeouts[0].callback();
    expect(sockets).toHaveLength(2);
    sockets[1].onclose();
    expect(timers.timeouts.at(-1).delay).toBe(8000);
    await timers.timeouts.at(-1).callback();
    await greet(sockets[2]);
    sockets[2].onclose();
    expect(timers.timeouts.at(-1).delay).toBe(4000);
  });

  test("retries when the dealer cannot be resolved", async () => {
    timers = captureTimers();
    const warn = spyOn(console, "warn").mockImplementation(() => {});
    let healthy = false;
    const { dealer, sockets } = setup({
      refresh: async () => {
        if (!healthy) throw new HttpError(503);
        return { dealer: "dealer.example:443" };
      },
    });
    await dealer.connect();
    expect(timers.timeouts.map((timeout) => timeout.delay)).toEqual([4000]);
    healthy = true;
    await timers.timeouts[0].callback();
    expect(sockets).toHaveLength(1);
    warn.mockRestore();
  });

  test("a failure that outlives a teardown schedules no retry", async () => {
    timers = captureTimers();
    const warn = spyOn(console, "warn").mockImplementation(() => {});
    const gate = Promise.withResolvers();
    const { dealer } = setup({ refresh: () => gate.promise });
    const connecting = dealer.connect();
    dealer.close();
    gate.reject(new HttpError(503));
    await connecting;
    expect(timers.timeouts).toEqual([]);
    warn.mockRestore();
  });

  test("rest cancels a pending retry", async () => {
    timers = captureTimers();
    const { dealer, sockets } = setup();
    await dealer.connect();
    sockets[0].onclose();
    dealer.rest();
    expect(timers.timeouts).toHaveLength(1);
    expect(dealer.connected).toBe(false);
  });

  test("replay re-announces the current cluster", async () => {
    const { dealer, sockets, clusters } = setup();
    await dealer.replay();
    expect(clusters).toEqual([]);
    await dealer.connect();
    await sockets[0].receive({ uri: "hm://connect-state/v1/cluster", payloads: [{ cluster: cluster() }] });
    await dealer.replay();
    expect(clusters).toHaveLength(2);
    expect(clusters[1]).toBe(clusters[0]);
  });

  test("resetBackoff restores the first retry delay", async () => {
    timers = captureTimers();
    const { dealer, sockets } = setup();
    await dealer.connect();
    sockets[0].onclose();
    await timers.timeouts[0].callback();
    dealer.resetBackoff();
    sockets[1].onclose();
    expect(timers.timeouts.at(-1).delay).toBe(4000);
  });
});

describe("Blocklist", () => {
  const setup = ({ onWeb = true, failCommand = false } = {}) => {
    const writes = [];
    const events = [];
    const sent = [];
    const pages = new Map([
      ["ban:undefined", { items: [{ uri: "spotify:track:banned1" }], next_page_token: "more" }],
      ["ban:more", { items: [{ uri: "spotify:track:banned2" }] }],
      ["artistban:undefined", { items: [{ uri: "spotify:artist:ban1" }] }],
    ]);
    const collection = async (path, body) => {
      if (path === "paging") return pages.get(`${body.set}:${body.pagination_token}`);
      writes.push(body);
      return {};
    };
    const commands = {
      send: async (body) => {
        if (failCommand) throw new Error("offline");
        sent.push(body);
      },
    };
    const blocklist = new Blocklist({
      collection,
      commands,
      webDevice: new Cell(onWeb ? "web-dev" : "other"),
      emit: (event, payload) => events.push([event, payload]),
    });
    return { blocklist, writes, events, sent };
  };

  test("loads every page of both block lists and publishes them", async () => {
    const { blocklist, events } = setup();
    await blocklist.load();
    expect(events).toEqual([["blocked", { uris: ["spotify:artist:ban1", "spotify:track:banned1", "spotify:track:banned2"] }]]);
  });

  test("blocks tracks by uri and by artist metadata", async () => {
    const { blocklist } = setup();
    await blocklist.load();
    expect(blocklist.blocks({ uri: "spotify:track:banned1" })).toBe(true);
    expect(blocklist.blocks({ uri: "spotify:track:fine", metadata: { artist_uri: "spotify:artist:ban1" } })).toBe(true);
    expect(blocklist.blocks({ uri: "spotify:track:fine", metadata: {} })).toBe(false);
    expect(blocklist.blocks({ uri: "spotify:track:fine" })).toBe(false);
  });

  test("set writes to the right collection and republishes", async () => {
    const { blocklist, writes, events } = setup();
    await blocklist.set("spotify:artist:a9", true);
    await blocklist.set("spotify:track:t9", true);
    await blocklist.set("spotify:track:t9", false);
    expect(writes).toEqual([
      { set: "artistban", items: [{ uri: "spotify:artist:a9" }] },
      { set: "ban", items: [{ uri: "spotify:track:t9" }] },
      { set: "ban", items: [{ uri: "spotify:track:t9", is_removed: true }] },
    ]);
    expect(events.map(([, payload]) => payload.uris)).toEqual([
      ["spotify:artist:a9"],
      ["spotify:artist:a9", "spotify:track:t9"],
      ["spotify:artist:a9"],
    ]);
  });

  test("set refuses anything but songs and artists", async () => {
    const { blocklist, writes } = setup();
    await expect(blocklist.set("spotify:album:x", true)).rejects.toThrow("Only songs and artists can be blocked");
    await expect(blocklist.set("spotify:constructor:x", true)).rejects.toThrow("Only songs and artists");
    expect(writes).toEqual([]);
  });

  const blockedNow = (overrides = {}) =>
    cluster({}, { track: { uri: "spotify:track:banned1", uid: "b1", metadata: {} }, playback_id: "pbB", ...overrides });

  test("skips a blocked track to the first allowed one", async () => {
    const { blocklist, sent } = setup();
    await blocklist.load();
    await blocklist.enforce(blockedNow());
    expect(sent).toEqual([{ endpoint: "skip_next", track: { uri: "spotify:track:t3", uid: "n3" } }]);
  });

  test("pauses when nothing allowed follows", async () => {
    const { blocklist, sent } = setup();
    await blocklist.load();
    await blocklist.enforce(blockedNow({ next_tracks: [{ uri: "spotify:track:banned2" }] }));
    expect(sent).toEqual([{ endpoint: "pause" }]);
  });

  test("handles each playback once", async () => {
    const { blocklist, sent } = setup();
    await blocklist.load();
    await blocklist.enforce(blockedNow());
    await blocklist.enforce(blockedNow());
    await blocklist.enforce(blockedNow({ playback_id: "pbC" }));
    expect(sent).toHaveLength(2);
  });

  test("retries a playback whose skip failed", async () => {
    const warn = spyOn(console, "warn").mockImplementation(() => {});
    const { blocklist } = setup({ failCommand: true });
    await blocklist.load();
    await blocklist.enforce(blockedNow());
    await blocklist.enforce(blockedNow());
    expect(warn).toHaveBeenCalledTimes(2);
    warn.mockRestore();
  });

  test("leaves playback alone when it is not blocked, paused, or elsewhere", async () => {
    const { blocklist, sent } = setup();
    await blocklist.load();
    await blocklist.enforce(cluster());
    await blocklist.enforce(blockedNow({ is_paused: true }));
    await blocklist.enforce(cluster({}, { track: undefined }));
    const elsewhere = setup({ onWeb: false });
    await elsewhere.blocklist.load();
    await elsewhere.blocklist.enforce(blockedNow());
    expect(sent).toEqual([]);
    expect(elsewhere.sent).toEqual([]);
  });
});

describe("commands", () => {
  const setup = ({ active = "web-dev", failures = [] } = {}) => {
    const posts = [];
    const events = [];
    const webDevice = new Cell("web-dev");
    const pending = [...failures];
    const client = {
      post: async (url, body) => {
        posts.push({ url, body });
        if (url.includes("/player/command/") && pending.length) throw new HttpError(pending.shift());
        return {};
      },
      put: async (url, body) => posts.push({ url, body, put: true }),
    };
    const current = cluster({ active_device_id: active });
    const dealer = { cluster: current };
    const commands = createCommands({
      client,
      endpoints: { spclient: async () => "https://spclient.example" },
      dealer,
      webDevice,
      emit: (event) => {
        events.push(event);
        if (event === "expired") webDevice.set("web-dev-2");
      },
    });
    return { commands, posts, events, dealer, webDevice };
  };

  const commandUrls = (posts) => posts.filter((entry) => entry.url.includes("/player/command/")).map((entry) => entry.url.split("/player/command/")[1]);

  test("routes a command to the active device", async () => {
    const { commands, posts } = setup({ active: "phone" });
    await commands.send({ endpoint: "pause" });
    expect(commandUrls(posts)).toEqual(["from/web-dev/to/phone"]);
    expect(posts[0].body).toEqual({ command: { endpoint: "pause" } });
  });

  test("routes to this device when the active one is unknown or absent", async () => {
    const unknown = setup({ active: "gone-device" });
    await unknown.commands.send({ endpoint: "pause" });
    const idle = setup({ active: undefined });
    await idle.commands.send({ endpoint: "pause" });
    expect(commandUrls(unknown.posts)).toEqual(["from/web-dev/to/web-dev"]);
    expect(commandUrls(idle.posts)).toEqual(["from/web-dev/to/web-dev"]);
  });

  test("falls back to this device when the active one is gone", async () => {
    const { commands, posts, events } = setup({ active: "phone", failures: [404] });
    await commands.send({ endpoint: "pause" });
    expect(commandUrls(posts)).toEqual(["from/web-dev/to/phone", "from/web-dev/to/web-dev"]);
    expect(events).toEqual([]);
  });

  test("re-registers when every route is gone", async () => {
    const { commands, posts, events, webDevice } = setup({ active: "phone", failures: [404, 410] });
    await commands.send({ endpoint: "resume" });
    expect(events).toEqual(["expired"]);
    expect(webDevice.value).toBe("web-dev-2");
    expect(commandUrls(posts)).toEqual(["from/web-dev/to/phone", "from/web-dev/to/web-dev", "from/web-dev-2/to/web-dev-2"]);
  });

  test("other failures pass straight through", async () => {
    const { commands, posts } = setup({ failures: [500] });
    await expect(commands.send({ endpoint: "pause" })).rejects.toThrow("Spotify returned 500");
    expect(commandUrls(posts)).toHaveLength(1);
  });

  test("builds play requests with origin, skip target and shuffle", async () => {
    const { commands, posts } = setup();
    await commands.play({ context: "spotify:playlist:p1", track: "spotify:track:t2", uid: "u2", shuffle: true });
    await commands.play({ context: "spotify:collection:x" });
    expect(posts[0].body.command).toEqual({
      endpoint: "play",
      context: { uri: "spotify:playlist:p1", url: "context://spotify:playlist:p1" },
      play_origin: { feature_identifier: "playlist", view_uri: "spotify:playlist:p1" },
      options: { skip_to: { track_uri: "spotify:track:t2", track_uid: "u2" }, player_options_override: { shuffling_context: true } },
    });
    expect(posts[1].body.command.play_origin.feature_identifier).toBe("harmony");
    expect(posts[1].body.command.options).toEqual({});
  });

  test("omits the uid when the track has none", async () => {
    const { commands, posts } = setup();
    await commands.play({ context: "spotify:artist:a1", track: "spotify:track:t2", shuffle: false });
    expect(posts[0].body.command.options).toEqual({
      skip_to: { track_uri: "spotify:track:t2" },
      player_options_override: { shuffling_context: false },
    });
  });

  test("transfers from the active device, or from this one", async () => {
    const { commands, posts, dealer } = setup({ active: "phone" });
    await commands.transfer({ device: "web-dev" });
    dealer.cluster = null;
    await commands.transfer({ paused: "resume" });
    expect(posts.map((entry) => [entry.url.split("/connect/")[1], entry.body])).toEqual([
      ["transfer/from/phone/to/web-dev", { transfer_options: { restore_paused: "restore" } }],
      ["transfer/from/web-dev/to/web-dev", { transfer_options: { restore_paused: "resume" } }],
    ]);
  });

  test("sets a device volume on Spotify's scale", async () => {
    const { commands, posts } = setup();
    await commands.setVolume({ device: "phone", level: 0.5 });
    expect(posts[0]).toMatchObject({ put: true, body: { volume: 32768 } });
    expect(posts[0].url).toEndWith("/connect/volume/from/web-dev/to/phone");
  });
});

describe("track details", () => {
  const setup = () => {
    const asked = [];
    const query = async (operation, variables) => {
      asked.push(variables.uris);
      return { tracks: variables.uris.map((uri, index) => track(index + 1, { uri, name: `Decorated ${uri.slice(-2)}` })) };
    };
    return { details: createDetails({ query }), asked };
  };

  test("decorates tracks once and reuses the answer", async () => {
    const { details, asked } = setup();
    const first = await details([{ uri: "spotify:track:t1", uid: "u1" }, { uri: "spotify:track:t2" }]);
    await details([{ uri: "spotify:track:t1" }]);
    expect(asked).toEqual([["spotify:track:t1", "spotify:track:t2"]]);
    expect(first[0]).toMatchObject({ type: "track", uri: "spotify:track:t1", uid: "u1", title: "Decorated t1" });
    expect(first[1].uid).toBeNull();
  });

  test("falls back to cluster metadata for episodes and unknown tracks", async () => {
    const { details, asked } = setup();
    const [episode] = await details([
      { uri: "spotify:episode:e9", metadata: { title: "Episode", artist_name: "Host", image_large_url: "spotify:image:big", duration: "90", is_explicit: "true", album_uri: "spotify:album:x" } },
    ]);
    expect(asked).toEqual([]);
    expect(episode).toEqual({
      type: "episode",
      uri: "spotify:episode:e9",
      uid: null,
      title: "Episode",
      subtitle: "Host",
      image: "https://i.scdn.co/image/big",
      duration: 90,
      albumUri: "spotify:album:x",
      explicit: true,
      artists: [],
    });
  });

  test("yields empty fields when nothing is known", async () => {
    const { details } = setup();
    const [bare] = await details([{ uri: "spotify:episode:e1" }]);
    expect(bare).toMatchObject({ title: "", subtitle: "", image: null, duration: 0, albumUri: null, explicit: false });
  });
});

describe("feed", () => {
  const setup = ({ watched = true, blocked = [] } = {}) => {
    const events = [];
    const presence = new Presence();
    presence.watched = watched;
    let rested = 0;
    const gates = [];
    const details = async (tracks) => {
      const gate = Promise.withResolvers();
      gates.push(gate);
      await gate.promise;
      return tracks.map((entry) => ({ type: "track", uri: entry.uri, liked: undefined }));
    };
    const likes = { mark: async (items) => items.forEach((item) => (item.liked = true)) };
    const feed = createFeed({
      emit: (event, payload) => events.push([event, payload]),
      details,
      likes,
      blocklist: { blocks: (entry) => blocked.includes(entry.uri) },
      presence,
      dealer: { rest: () => rested++ },
      webDevice: new Cell("web-dev"),
    });
    const players = () => events.filter(([event]) => event === "player");
    const nows = () => events.filter(([event]) => event === "now").map(([, payload]) => payload);
    return { feed, events, players, nows, gates, rested: () => rested };
  };

  test("publishes the current track and the playable, unblocked queue", async () => {
    const { feed, players, gates } = setup({ blocked: ["spotify:track:t2"] });
    const publishing = feed(cluster());
    gates[0].resolve();
    await publishing;
    const [[event, payload]] = players();
    expect(event).toBe("player");
    expect(payload.track).toMatchObject({ uri: "spotify:track:t1", liked: true });
    expect(payload.queue.map((entry) => entry.uri)).toEqual(["spotify:track:t3", "spotify:episode:e9"]);
  });

  test("limits the queue to thirty tracks", async () => {
    const { feed, players, gates } = setup();
    const many = Array.from({ length: 45 }, (_, index) => ({ uri: `spotify:track:q${index}` }));
    const publishing = feed(cluster({}, { next_tracks: many }));
    gates[0].resolve();
    await publishing;
    expect(players()[0][1].queue).toHaveLength(30);
  });

  test("publishes without a current track", async () => {
    const { feed, players, gates } = setup();
    const publishing = feed(cluster({}, { track: undefined, next_tracks: [] }));
    gates[0].resolve();
    await publishing;
    expect(players()[0][1]).toMatchObject({ track: null, queue: [] });
  });

  test("drops an answer that a newer update overtook", async () => {
    const { feed, players, gates } = setup();
    const slow = feed(cluster({}, { playback_id: "old" }));
    const fast = feed(cluster({}, { playback_id: "new", context_uri: "spotify:album:newer" }));
    gates[1].resolve();
    await fast;
    gates[0].resolve();
    await slow;
    expect(players()).toHaveLength(1);
    expect(players()[0][1].context).toBe("spotify:album:newer");
  });

  test("publishes no player state while unwatched and lets an idle dealer rest", async () => {
    const quiet = setup({ watched: false });
    await quiet.feed(cluster({}, { is_paused: true }));
    expect([quiet.players(), quiet.rested()]).toEqual([[], 1]);
    const busy = setup({ watched: false });
    await busy.feed(cluster());
    expect([busy.players(), busy.rested()]).toEqual([[], 0]);
  });

  test("reports what is playing even while the app is not watched", async () => {
    const clock = spyOn(Date, "now").mockReturnValue(NOW);
    const { feed, nows } = setup({ watched: false });
    await feed(cluster());
    await feed(cluster({}, { is_paused: true, track: { uri: "local:file" } }));
    clock.mockRestore();
    expect(nows()).toEqual([
      { uri: "spotify:track:t1", playing: true, position: 7000, duration: 200000 },
      { uri: null, playing: false, position: 5000, duration: 200000 },
    ]);
  });
});
