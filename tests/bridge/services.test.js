import { beforeAll, describe, expect, spyOn, test } from "bun:test";
import { Presence } from "../../app/src/main/assets/bridge/background/connect/presence.js";
import { createLibrary } from "../../app/src/main/assets/bridge/background/services/library.js";
import { createLifecycle } from "../../app/src/main/assets/bridge/background/services/lifecycle.js";
import { createLikes } from "../../app/src/main/assets/bridge/background/services/likes.js";
import { createPages } from "../../app/src/main/assets/bridge/background/services/pages/index.js";
import { createPlaylists } from "../../app/src/main/assets/bridge/background/services/playlists.js";
import { createProfile } from "../../app/src/main/assets/bridge/background/services/profile.js";
import {
  createQueue,
  indexOfTrack,
  movedToFront,
  withoutTrack,
} from "../../app/src/main/assets/bridge/background/services/queue.js";
import { createRootlist } from "../../app/src/main/assets/bridge/background/services/rootlist.js";
import { createSaved } from "../../app/src/main/assets/bridge/background/services/saved.js";
import { createRouter } from "../../app/src/main/assets/bridge/background/router.js";
import { createHost } from "../../app/src/main/assets/bridge/background/host.js";
import { cluster, playlist, track } from "./support/fixtures.js";
import { installDomParser } from "./support/platform.js";

beforeAll(installDomParser);

const recorder = (answers = {}) => {
  const calls = [];
  const query = async (operation, variables) => {
    calls.push([operation, variables]);
    const answer = answers[operation];
    if (!answer) throw new Error(`unexpected operation ${operation}`);
    return typeof answer === "function" ? answer(variables) : answer;
  };
  return { query, calls, operations: () => calls.map(([operation]) => operation) };
};

const quietly = async (action) => {
  const warn = spyOn(console, "warn").mockImplementation(() => {});
  try {
    return await action(warn);
  } finally {
    warn.mockRestore();
  }
};

describe("queue editing", () => {
  const list = [
    { uri: "spotify:track:a", uid: "1" },
    { uri: "spotify:track:b", uid: "2" },
    { uri: "spotify:track:a", uid: "3" },
  ];

  test("indexOfTrack matches by uri and, when given, uid", () => {
    expect(indexOfTrack(list, "spotify:track:b")).toBe(1);
    expect(indexOfTrack(list, "spotify:track:a")).toBe(0);
    expect(indexOfTrack(list, "spotify:track:a", "3")).toBe(2);
    expect(() => indexOfTrack(list, "spotify:track:a", "9")).toThrow("That song already left the queue");
    expect(() => indexOfTrack(list, "spotify:track:zzz")).toThrow("That song already left the queue");
  });

  test("withoutTrack and movedToFront never mutate their input", () => {
    const snapshot = structuredClone(list);
    expect(withoutTrack(list, { uri: "spotify:track:b" }).map((entry) => entry.uid)).toEqual(["1", "3"]);
    expect(movedToFront(list, { uri: "spotify:track:a", uid: "3" }).map((entry) => entry.uid)).toEqual(["3", "1", "2"]);
    expect(list).toEqual(snapshot);
  });

  const setup = (state = cluster().player_state) => {
    const sent = [];
    const queue = createQueue({ commands: { send: async (body) => sent.push(body) }, dealer: { cluster: state ? { player_state: state } : null } });
    return { queue, sent };
  };

  test("rewrites the queue through set_queue while keeping history and revision", async () => {
    const { queue, sent } = setup();
    await queue.unqueue({ uri: "spotify:track:t3", uid: "n3" });
    expect(sent[0]).toEqual({
      endpoint: "set_queue",
      next_tracks: cluster().player_state.next_tracks.filter((entry) => entry.uid !== "n3"),
      prev_tracks: [{ uri: "spotify:track:t0", uid: "p0" }],
      queue_revision: "rev1",
    });
  });

  test("removes several tracks in one command and moves one to the front", async () => {
    const { queue, sent } = setup();
    await queue.unqueueMany({ items: [{ uri: "spotify:track:t2" }, { uri: "spotify:episode:e9", uid: "n4" }] });
    await queue.playNext({ uri: "spotify:ad:x", uid: "n5" });
    expect(sent[0].next_tracks.map((entry) => entry.uid)).toEqual(["n3", "n5"]);
    expect(sent[1].next_tracks.map((entry) => entry.uid)).toEqual(["n5", "n2", "n3", "n4"]);
  });

  test("refuses to edit when nothing is playing", async () => {
    const { queue, sent } = setup(null);
    await expect(queue.unqueue({ uri: "spotify:track:a" })).rejects.toThrow("Nothing is playing");
    expect(sent).toEqual([]);
  });

  test("enqueue adds by uri", async () => {
    const { queue, sent } = setup();
    await queue.enqueue({ uri: "spotify:track:t5" });
    expect(sent).toEqual([{ endpoint: "add_to_queue", track: { uri: "spotify:track:t5" } }]);
  });
});

describe("likes", () => {
  const lookup = ({ uris }) => ({ lookup: uris.map((uri, index) => [{ data: { saved: index % 2 === 0 } }]) });

  test("marks tracks in batches of fifty", async () => {
    const { query, calls } = recorder({ areEntitiesInLibrary: lookup });
    const items = Array.from({ length: 120 }, (_, index) => ({ type: "track", uri: `spotify:track:${index}` }));
    items.push({ type: "album", uri: "spotify:album:skip" });
    await createLikes({ query }).mark(items);
    expect(calls.map(([, variables]) => variables.uris.length)).toEqual([50, 50, 20]);
    expect(items[0].liked).toBe(true);
    expect(items[1].liked).toBe(false);
    expect(items[50].liked).toBe(true);
    expect(items.at(-1).liked).toBeUndefined();
  });

  test("a failing batch is skipped and the rest are still marked", async () => {
    let calls = 0;
    const likes = createLikes({
      query: async (operation, variables) => {
        if (++calls === 1) throw new Error("offline");
        return lookup(variables);
      },
    });
    const items = Array.from({ length: 60 }, (_, index) => ({ type: "track", uri: `spotify:track:${index}` }));
    await quietly(() => likes.mark(items));
    expect(items[0].liked).toBeUndefined();
    expect(items[50].liked).toBe(true);
  });

  test("state flattens the lookup", async () => {
    const { query } = recorder({ areEntitiesInLibrary: { lookup: [[{ data: { saved: true } }], [null]] } });
    expect(await createLikes({ query }).state(["a", "b"])).toEqual([true, false]);
  });
});

describe("saved", () => {
  const setup = ({ hasPlaylist = false, stateFails = false } = {}) => {
    const rootlist = { changes: [], add: async (uri) => rootlist.changes.push(["add", uri]), remove: async (uri) => rootlist.changes.push(["remove", uri]) };
    const { query, calls } = recorder({ addToLibrary: {}, removeFromLibrary: {} });
    let replays = 0;
    const saved = createSaved({
      query,
      likes: {
        state: async ([uri]) => {
          if (stateFails) throw new Error("offline");
          return [uri.endsWith("t1")];
        },
      },
      library: { hasPlaylist: async () => hasPlaylist },
      rootlist,
      replay: async () => replays++,
    });
    return { saved, rootlist, calls, replays: () => replays };
  };

  test("isSaved asks the library for playlists and likes for everything else", async () => {
    const { saved } = setup({ hasPlaylist: true });
    expect(await saved.isSaved("spotify:playlist:p1")).toBe(true);
    expect(await saved.isSaved("spotify:track:t1")).toBe(true);
    expect(await saved.isSaved("spotify:track:t2")).toBe(false);
  });

  test("isSaved answers false when the lookup fails", async () => {
    const { saved } = setup({ stateFails: true });
    expect(await quietly(() => saved.isSaved("spotify:track:t1"))).toBe(false);
  });

  test("liking a track goes through the library and refreshes the player", async () => {
    const { saved, calls, replays } = setup();
    await saved.handlers.like({ uri: "spotify:track:t1", on: true });
    await saved.handlers.like({ uri: "spotify:album:al1", on: false });
    expect(calls).toEqual([
      ["addToLibrary", { libraryItemUris: ["spotify:track:t1"] }],
      ["removeFromLibrary", { libraryItemUris: ["spotify:album:al1"] }],
    ]);
    expect(replays()).toBe(2);
  });

  test("saving a playlist edits the rootlist only when it needs to", async () => {
    const fresh = setup({ hasPlaylist: false });
    await fresh.saved.handlers.like({ uri: "spotify:playlist:p1", on: true });
    await fresh.saved.handlers.like({ uri: "spotify:playlist:p1", on: false });
    expect(fresh.rootlist.changes).toEqual([["add", "spotify:playlist:p1"]]);
    const owned = setup({ hasPlaylist: true });
    await owned.saved.handlers.like({ uri: "spotify:playlist:p1", on: true });
    await owned.saved.handlers.like({ uri: "spotify:playlist:p1", on: false });
    expect(owned.rootlist.changes).toEqual([["remove", "spotify:playlist:p1"]]);
  });
});

describe("rootlist", () => {
  const setup = (items) => {
    const posts = [];
    const gets = [];
    const client = {
      get: async (url) => {
        gets.push(url);
        return { contents: { items } };
      },
      post: async (url, body) => posts.push({ url, body }),
    };
    const rootlist = createRootlist({ client, spclient: async () => "https://sp.example", account: { username: async () => "me user" } });
    return { rootlist, posts, gets };
  };

  test("reads the entry from the encoded user's rootlist", async () => {
    const { rootlist, gets } = setup([{ uri: "spotify:playlist:p1", attributes: { public: true } }]);
    expect(await rootlist.published("spotify:playlist:p1")).toBe(true);
    expect(await rootlist.published("spotify:playlist:other")).toBe(false);
    expect(gets[0]).toMatch(/^https:\/\/sp\.example\/playlist\/v2\/user\/me%20user\/rootlist\?decorate=revision,length,attributes,timestamp,owner,capabilities&bustCache=\d+$/);
  });

  test("setPublished changes nothing when the state already matches", async () => {
    const { rootlist, posts } = setup([{ uri: "spotify:playlist:p1", attributes: { public: true } }, { uri: "spotify:playlist:p2", attributes: {} }]);
    await rootlist.setPublished("spotify:playlist:p1", true);
    await rootlist.setPublished("spotify:playlist:p2", false);
    expect(posts).toEqual([]);
    await rootlist.setPublished("spotify:playlist:p2", true);
    await rootlist.setPublished("spotify:playlist:p1", false);
    expect(posts.map((entry) => entry.body.deltas[0].ops[0].updateItemAttributes.newAttributes.values.public)).toEqual([true, false]);
    expect(posts[0].url).toBe("https://sp.example/playlist/v2/user/me%20user/rootlist/changes");
  });

  test("add and remove post list changes", async () => {
    const { rootlist, posts } = setup([]);
    await rootlist.add("spotify:playlist:p1");
    await rootlist.remove("spotify:playlist:p1");
    expect(posts.map((entry) => entry.body.deltas[0].ops[0].kind)).toEqual(["ADD", "REM"]);
  });
});

describe("library", () => {
  const items = (count, offset = 0) =>
    Array.from({ length: count }, (_, index) => ({ pinned: index === 0, item: { data: playlist(offset + index + 1) } }));

  test("lists the library with pin and ownership flags", async () => {
    const { query, calls } = recorder({
      libraryV3: () => ({
        me: {
          libraryV3: {
            items: [...items(2), { item: { data: { nothing: true } } }],
            availableFilters: [{ id: "Playlists", name: "Playlists", extra: 1 }],
            availableSortOrders: [{ id: "Recents", name: "Recents" }],
            totalCount: 90,
          },
        },
      }),
    });
    const library = createLibrary({ query, account: { username: async () => "me_user" } });
    const listed = await library.handlers.library({ filter: "Playlists", offset: 50, text: "q", order: "Recents", folder: "spotify:user:me:folder:f" });
    expect(listed.items.map((item) => [item.uri, item.pinned, item.owned])).toEqual([
      ["spotify:playlist:p1", true, true],
      ["spotify:playlist:p2", false, false],
    ]);
    expect(listed).toMatchObject({ filters: [{ id: "Playlists", name: "Playlists" }], orders: [{ id: "Recents", name: "Recents" }], total: 90, next: 53 });
    expect(calls[0][1]).toMatchObject({ filters: ["Playlists"], order: "Recents", textFilter: "q", offset: 50, limit: 50, folderUri: "spotify:user:me:folder:f", flatten: false });
  });

  test("lists with defaults when no options are given", async () => {
    const { query, calls } = recorder({ libraryV3: { me: { libraryV3: { items: [], totalCount: 0 } } } });
    const listed = await createLibrary({ query, account: { username: async () => "x" } }).handlers.library({});
    expect(listed).toEqual({ items: [], filters: [], orders: [], total: 0, next: 0 });
    expect(calls[0][1]).toMatchObject({ filters: [], order: null, textFilter: "", offset: 0, folderUri: null });
  });

  test("findPlaylist walks every page until it finds the playlist", async () => {
    const { query, calls } = recorder({
      libraryV3: ({ offset }) => ({ me: { libraryV3: { items: offset === 0 ? items(2) : items(1, 2), totalCount: 250 } } }),
    });
    const library = createLibrary({ query, account: { username: async () => "x" } });
    expect((await library.findPlaylist("spotify:playlist:p3")).item.data.name).toBe("Playlist 3");
    expect(calls.map(([, variables]) => variables.offset)).toEqual([0, 200]);
    expect(await library.hasPlaylist("spotify:playlist:p99")).toBe(false);
    expect(calls.map(([, variables]) => variables.offset).slice(2)).toEqual([0, 200]);
  });

  test("findPlaylist narrows the search by text", async () => {
    const { query, calls } = recorder({ libraryV3: { me: { libraryV3: { items: items(1), totalCount: 1 } } } });
    await createLibrary({ query, account: { username: async () => "x" } }).findPlaylist("spotify:playlist:p1", "Play");
    expect(calls[0][1]).toMatchObject({ filters: ["Playlists"], textFilter: "Play", flatten: true, limit: 200 });
  });
});

describe("playlists", () => {
  const setup = ({ permission = "VIEWER", entry = { pinned: true }, published = false, made = { uri: "spotify:playlist:new1" } } = {}) => {
    const posts = [];
    const steps = [];
    const { query, calls } = recorder({
      addToPlaylist: {},
      moveItemsInPlaylist: {},
      removeFromPlaylist: {},
      editablePlaylists: { me: { editablePlaylists: { items: [{ item: { data: playlist(1) }, curates: true }, { item: { data: { uri: "spotify:album:x", name: "Album" } }, curates: false }, { item: { data: playlist(2) } }] } } },
      fetchPlaylist: { playlistV2: { description: "<p>About <b>it</b></p>" } },
    });
    const client = {
      get: async (url) => {
        steps.push(["get", url.split("/").slice(-3).join("/")]);
        return { permissionLevel: permission, keep: "me" };
      },
      post: async (url, body) => {
        posts.push({ url, body });
        return url.endsWith("/playlist/v2/playlist") ? made : {};
      },
    };
    const rootlist = {
      published: async () => published,
      setPublished: async (uri, on) => steps.push(["setPublished", uri, on]),
      add: async (uri) => steps.push(["add", uri]),
      remove: async (uri) => steps.push(["remove", uri]),
    };
    const library = { findPlaylist: async (uri, name) => (name === "missing" ? null : entry) };
    const handlers = createPlaylists({ query, client, spclient: async () => "https://sp.example", rootlist, library });
    return { handlers, posts, steps, calls };
  };

  test("making a playlist private unpublishes it first, then blocks the base permission", async () => {
    const { handlers, posts, steps } = setup();
    await handlers.setPrivate({ uri: "spotify:playlist:p1", on: true });
    expect(steps[0]).toEqual(["setPublished", "spotify:playlist:p1", false]);
    expect(posts).toEqual([{ url: "https://sp.example/playlist-permission/v1/playlist/p1/permission/base", body: { permissionLevel: "BLOCKED", keep: "me" } }]);
  });

  test("making a playlist public only restores the viewer permission", async () => {
    const { handlers, posts, steps } = setup({ permission: "BLOCKED" });
    await handlers.setPrivate({ uri: "spotify:playlist:p1", on: false });
    expect(steps.some(([name]) => name === "setPublished")).toBe(false);
    expect(posts[0].body.permissionLevel).toBe("VIEWER");
  });

  test("playlistState reads permission, profile visibility and pin", async () => {
    expect(await setup({ permission: "BLOCKED", published: true }).handlers.playlistState({ uri: "spotify:playlist:p1" })).toEqual({ private: true, published: true, pinned: true });
    expect(await setup({ permission: "CONTRIBUTOR", entry: { pinned: false } }).handlers.playlistState({ uri: "spotify:playlist:p1", name: "Play" })).toEqual({ private: false, published: false, pinned: false });
    expect(await setup({ entry: null }).handlers.playlistState({ uri: "spotify:playlist:p1" })).toMatchObject({ pinned: null });
  });

  test("playlistState falls back to an unfiltered search when the name finds nothing", async () => {
    expect(await setup().handlers.playlistState({ uri: "spotify:playlist:p1", name: "missing" })).toMatchObject({ pinned: true });
  });

  test("createPlaylist adds it to the rootlist and fills it", async () => {
    const { handlers, steps, calls, posts } = setup();
    expect(await handlers.createPlaylist({ name: "Fresh", uris: ["spotify:track:t1"] })).toEqual({ uri: "spotify:playlist:new1" });
    expect(posts[0].body.ops[0].updateListAttributes.newAttributes.values.name).toBe("Fresh");
    expect(steps).toEqual([["add", "spotify:playlist:new1"]]);
    expect(calls[0]).toEqual(["addToPlaylist", { playlistUri: "spotify:playlist:new1", playlistItemUris: ["spotify:track:t1"], newPosition: { moveType: "BOTTOM_OF_PLAYLIST", fromUid: null } }]);
  });

  test("createPlaylist without tracks skips the fill, and fails clearly when Spotify refuses", async () => {
    const empty = setup();
    await empty.handlers.createPlaylist({ name: "Fresh" });
    expect(empty.calls).toEqual([]);
    await expect(setup({ made: {} }).handlers.createPlaylist({ name: "Broken" })).rejects.toThrow("Spotify didn't create the playlist");
  });

  test("editablePlaylists lists only playlists and marks the ones that already contain the track", async () => {
    const { handlers } = setup();
    const { items } = await handlers.editablePlaylists({ uri: "spotify:track:t1" });
    expect(items.map((item) => [item.uri, item.added])).toEqual([["spotify:playlist:p1", true], ["spotify:playlist:p2", false]]);
  });

  test("edits go to the playlist changes endpoint", async () => {
    const { handlers, posts } = setup();
    await handlers.editPlaylist({ uri: "spotify:playlist:p1", name: "Renamed", description: "Words" });
    expect(posts[0].url).toBe("https://sp.example/playlist/v2/playlist/p1/changes");
    expect(posts[0].body.deltas[0].ops[0].updateListAttributes.newAttributes.values).toMatchObject({ name: "Renamed", description: "Words" });
  });

  test("moves, removals, pins and descriptions use the matching operations", async () => {
    const { handlers, calls } = setup();
    await handlers.moveInPlaylist({ playlist: "spotify:playlist:p1", uid: "u1", other: "u2", after: true });
    await handlers.moveInPlaylist({ playlist: "spotify:playlist:p1", uid: "u1", other: "u2", after: false });
    await handlers.removeFromPlaylist({ playlist: "spotify:playlist:p1", uid: "u1" });
    expect((await handlers.playlistDescription({ uri: "spotify:playlist:p1" })).description).toBe("About it");
    expect(calls.slice(0, 3).map(([operation, variables]) => [operation, variables.newPosition?.moveType ?? variables.uids])).toEqual([
      ["moveItemsInPlaylist", "AFTER_UID"],
      ["moveItemsInPlaylist", "BEFORE_UID"],
      ["removeFromPlaylist", ["u1"]],
    ]);
  });
});

describe("profile", () => {
  test("connections only accept followers and following", async () => {
    const gets = [];
    const { query } = recorder();
    const handlers = createProfile({
      query,
      client: { get: async (url) => (gets.push(url), { profiles: [{ uri: "spotify:user:u1", name: "One", image_url: "spotify:image:zz" }] }) },
      spclient: async () => "https://sp.example",
    });
    expect((await handlers.connections({ uri: "spotify:user:me%20user", kind: "followers" })).items[0].title).toBe("One");
    expect(gets[0]).toBe("https://sp.example/user-profile-view/v3/profile/me%2520user/followers?market=from_token");
    await expect(handlers.connections({ uri: "spotify:user:me", kind: "../admin" })).rejects.toThrow("Unknown connection kind");
  });
});

describe("pages", () => {
  const pages = (answers = {}) => {
    const { query, calls } = recorder(answers);
    const dependencies = {
      query,
      client: {},
      spclient: async () => "",
      likes: { mark: async (items) => items },
      saved: { isSaved: async () => false },
      account: { username: async () => "me_user" },
    };
    return { open: createPages(dependencies).open, calls };
  };

  test("routes every URI shape to its page", async () => {
    const { open, calls } = pages({
      fetchLibraryTracks: { me: { library: { tracks: { items: [], totalCount: 0 } } } },
      fetchPlaylist: { playlistV2: { name: "P", content: { items: [], totalCount: 0 } } },
    });
    expect((await open({ uri: "spotify:collection:tracks" })).type).toBe("collection");
    expect((await open({ uri: "spotify:user:me_user:collection" })).type).toBe("collection");
    expect((await open({ uri: "spotify:playlist:p1" })).type).toBe("playlist");
    expect((await open({ uri: "spotify:user:x:playlist:p9" })).type).toBe("playlist");
    expect(calls.map(([operation]) => operation)).toEqual(["fetchLibraryTracks", "fetchLibraryTracks", "fetchPlaylist", "fetchPlaylist"]);
  });

  test("rejects URIs that have no page", async () => {
    const { open } = pages();
    await expect(open({ uri: "spotify:foo:1" })).rejects.toThrow("This can't be opened yet");
    await expect(open({ uri: "spotify:constructor:1" })).rejects.toThrow("This can't be opened yet");
  });

  test("the playlist page flags playlists you own and can edit", async () => {
    const { open } = pages({
      fetchPlaylist: {
        playlistV2: {
          name: "Mine",
          ownerV2: { data: { username: "me_user", name: "Me" } },
          currentUserCapabilities: { canEditItems: true },
          content: { items: [{ uid: "u1", itemV2: { data: track(1) } }], totalCount: 9 },
        },
      },
    });
    expect(await open({ uri: "spotify:playlist:p1", offset: 100 })).toMatchObject({
      type: "playlist",
      title: "Mine",
      owned: true,
      editable: true,
      saved: false,
      total: 9,
      next: 101,
      tracks: [{ uri: "spotify:track:t1", uid: "u1" }],
    });
  });

  test("the album page stamps its cover and uri onto tracks and appends the year", async () => {
    const { open } = pages({
      getAlbum: {
        albumUnion: {
          name: "Album 1",
          artists: { items: [{ uri: "spotify:artist:a1", profile: { name: "Artist 1" } }] },
          coverArt: { sources: [{ url: "https://images.example/cover", width: 640 }] },
          date: { isoString: "2001-05-06T00:00:00Z" },
          tracksV2: { items: [{ track: track(1) }], totalCount: 1 },
        },
      },
    });
    const page = await open({ uri: "spotify:album:al1" });
    expect(page).toMatchObject({ subtitle: "Artist 1 · 2001", image: "https://images.example/cover", total: 1, next: 1 });
    expect(page.tracks[0]).toMatchObject({ image: "https://images.example/cover", albumUri: "spotify:album:al1" });
  });
});

describe("lifecycle", () => {
  const setup = ({ signedIn = true, bearer = "Bearer x", connected = false, playing = false, probeFails = false } = {}) => {
    const events = [];
    const log = [];
    const presence = new Presence();
    const dealer = {
      cluster: playing ? cluster() : cluster({}, { is_paused: true }),
      connected,
      connect: async () => log.push("connect"),
      close: () => log.push("close"),
      rest: () => log.push("rest"),
      replay: async () => log.push("replay"),
      resetBackoff: () => log.push("resetBackoff"),
    };
    const { query } = recorder({
      profileAttributes: () => {
        log.push("probe");
        if (probeFails) throw new Error("expired");
        return {};
      },
    });
    const lifecycle = createLifecycle({
      emit: (event, payload) => events.push([event, payload]),
      session: { isSignedIn: async () => signedIn },
      credentials: { bearer },
      dealer,
      presence,
      query,
    });
    return { lifecycle, events, log, presence };
  };

  test("publishSession announces the session and connects or closes", async () => {
    const on = setup();
    await on.lifecycle.publishSession();
    expect(on.events).toEqual([["session", { signedIn: true }]]);
    expect(on.log).toEqual(["connect"]);
    const off = setup({ signedIn: false });
    await off.lifecycle.publishSession();
    expect(off.events).toEqual([["session", { signedIn: false }]]);
    expect(off.log).toEqual(["close"]);
  });

  test("going to the background rests the connection unless audio is playing", async () => {
    const quiet = setup();
    await quiet.lifecycle.handlers.watch({ on: false });
    const busy = setup({ playing: true });
    await busy.lifecycle.handlers.watch({ on: false });
    expect(quiet.log).toEqual(["rest"]);
    expect(busy.log).toEqual([]);
    expect(quiet.presence.watched).toBe(false);
  });

  test("returning to the foreground replays the state of a live connection", async () => {
    const { lifecycle, log } = setup({ connected: true });
    await lifecycle.handlers.watch({ on: true });
    expect(log).toEqual(["replay"]);
  });

  test("returning to the foreground reconnects after verifying the token", async () => {
    const { lifecycle, log } = setup();
    await lifecycle.handlers.watch({ on: true });
    expect(log).toEqual(["resetBackoff", "probe", "connect"]);
  });

  test("a failed token probe does not stop the reconnect", async () => {
    const { lifecycle, log } = setup({ probeFails: true });
    await quietly(() => lifecycle.handlers.watch({ on: true }));
    expect(log).toEqual(["resetBackoff", "probe", "connect"]);
  });

  test("does nothing without a token or a session", async () => {
    const noToken = setup({ bearer: null });
    await noToken.lifecycle.handlers.watch({ on: true });
    const signedOut = setup({ signedIn: false });
    await signedOut.lifecycle.handlers.watch({ on: true });
    expect(noToken.log).toEqual([]);
    expect(signedOut.log).toEqual([]);
  });

  test("sounding keeps the connection alive and releases it when idle", async () => {
    const { lifecycle, log, presence } = setup();
    await lifecycle.handlers.watch({ on: false });
    log.length = 0;
    await lifecycle.handlers.sounding({ on: true });
    expect([presence.sounding, ...log]).toEqual([true, "connect"]);
    log.length = 0;
    await lifecycle.handlers.sounding({ on: false });
    expect(log).toEqual(["rest"]);
  });

  test("refresh republishes session and player", async () => {
    const { lifecycle, log } = setup();
    await lifecycle.handlers.refresh();
    expect(log).toEqual(["connect", "replay"]);
  });
});

describe("router", () => {
  test("dispatches to the named handler", async () => {
    const router = createRouter([{ ping: (params) => ({ pong: params.n }) }, { other: () => 1 }]);
    expect(router.names()).toEqual(["ping", "other"]);
    expect(await router.dispatch("ping", { n: 2 })).toEqual({ pong: 2 });
  });

  test("rejects duplicate and unknown methods", () => {
    expect(() => createRouter([{ a: () => 1 }, { a: () => 2 }])).toThrow("Bridge method a is defined twice");
    const router = createRouter([{ a: () => 1 }]);
    expect(() => router.dispatch("b", {})).toThrow("Unknown bridge method b");
    expect(() => router.dispatch("constructor", {})).toThrow("Unknown bridge method constructor");
    expect(() => router.dispatch("toString", {})).toThrow("Unknown bridge method toString");
  });
});

describe("host", () => {
  const setup = (handlers) => {
    const sent = [];
    let listener;
    const port = { postMessage: (message) => sent.push(message), onMessage: { addListener: (callback) => (listener = callback) } };
    const host = createHost(port);
    host.serve(createRouter([handlers]));
    return { host, sent, request: (message) => listener(message) };
  };

  test("emits events with their payload", () => {
    const { host, sent } = setup({});
    host.emit("ready");
    host.emit("session", { signedIn: true });
    expect(sent).toEqual([{ event: "ready" }, { event: "session", signedIn: true }]);
  });

  test("answers requests with their id and result, defaulting to an empty object", async () => {
    const { sent, request } = setup({ echo: (params) => params, nothing: () => undefined });
    await request({ id: 1, method: "echo", params: { a: 1 } });
    await request({ id: 2, method: "nothing" });
    await request({ id: 3, method: "echo" });
    expect(sent).toEqual([{ id: 1, result: { a: 1 } }, { id: 2, result: {} }, { id: 3, result: {} }]);
  });

  test("turns failures into error replies", async () => {
    await quietly(async () => {
      const { sent, request } = setup({
        broken: async () => {
          throw new Error("Spotify returned 500");
        },
      });
      await request({ id: 7, method: "broken", params: {} });
      await request({ id: 8, method: "missing", params: {} });
      expect(sent).toEqual([
        { id: 7, error: "Spotify returned 500" },
        { id: 8, error: "Unknown bridge method missing" },
      ]);
    });
  });
});
