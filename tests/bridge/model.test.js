import { beforeAll, describe, expect, test } from "bun:test";
import { entities, entity, headOf, unwrap } from "../../app/src/main/assets/bridge/background/model/entity.js";
import { imageUrl, largestImage, pickImage } from "../../app/src/main/assets/bridge/background/model/images.js";
import { profileEntities } from "../../app/src/main/assets/bridge/background/model/profiles.js";
import { labelOf, populated, section } from "../../app/src/main/assets/bridge/background/model/sections.js";
import {
  idOf,
  isPlayable,
  kindOf,
  routeOf,
  typeOf,
  userOf,
} from "../../app/src/main/assets/bridge/background/model/uri.js";
import { album, artist, playlist, sources, track } from "./support/fixtures.js";
import { installDomParser } from "./support/platform.js";

beforeAll(installDomParser);

describe("uri", () => {
  test("reads the segments of a Spotify URI", () => {
    expect(typeOf("spotify:track:abc")).toBe("track");
    expect(idOf("spotify:track:abc")).toBe("abc");
    expect(userOf("spotify:user:someone:collection")).toBe("someone");
  });

  test("kindOf resolves user folders and collections", () => {
    expect(kindOf("spotify:user:me:folder:f1")).toBe("folder");
    expect(kindOf("spotify:user:me:collection")).toBe("collection");
    expect(kindOf("spotify:user:me")).toBe("user");
    expect(kindOf("spotify:album:a")).toBe("album");
  });

  test("routeOf treats legacy user-scoped URIs like their page type", () => {
    expect(routeOf("spotify:collection:tracks")).toBe("collection");
    expect(routeOf("spotify:user:me:collection")).toBe("collection");
    expect(routeOf("spotify:user:me:playlist:p9")).toBe("playlist");
    expect(routeOf("spotify:playlist:p9")).toBe("playlist");
    expect(routeOf("spotify:user:me")).toBe("user");
    expect(routeOf("spotify:show:s")).toBe("show");
  });

  test("isPlayable accepts tracks and episodes only", () => {
    expect(isPlayable("spotify:track:a")).toBe(true);
    expect(isPlayable("spotify:episode:a")).toBe(true);
    expect(isPlayable("spotify:ad:a")).toBe(false);
    expect(isPlayable("track:a")).toBe(false);
  });
});

describe("images", () => {
  const sized = (...widths) => widths.map((width) => ({ url: `w${width}`, width }));

  test("pickImage prefers the smallest source of at least 300px", () => {
    expect(pickImage(sized(640, 64, 300))).toBe("w300");
    expect(pickImage(sized(64, 640))).toBe("w640");
  });

  test("pickImage falls back to the largest source", () => {
    expect(pickImage(sized(64, 128))).toBe("w128");
  });

  test("pickImage treats missing widths as zero", () => {
    expect(pickImage([{ url: "bare" }])).toBe("bare");
  });

  test("pickImage and largestImage handle empty input", () => {
    expect(pickImage([])).toBeNull();
    expect(pickImage(undefined)).toBeNull();
    expect(largestImage(null)).toBeNull();
  });

  test("largestImage returns the widest source", () => {
    expect(largestImage(sized(64, 640, 300))).toBe("w640");
  });

  test("imageUrl expands spotify:image URIs and passes other values through", () => {
    expect(imageUrl("spotify:image:abcd")).toBe("https://i.scdn.co/image/abcd");
    expect(imageUrl("https://example.com/x.jpg")).toBe("https://example.com/x.jpg");
    expect(imageUrl(undefined)).toBeNull();
    expect(imageUrl("")).toBeNull();
  });
});

describe("entity", () => {
  test("normalises a track", () => {
    expect(entity(track(3))).toEqual({
      type: "track",
      uri: "spotify:track:t3",
      uid: null,
      title: "Track 3",
      subtitle: "Artist 3",
      mix: false,
      explicit: true,
      plays: 30,
      owner: null,
      image: "https://images.example/al3/300",
      full: "https://images.example/al3/640",
      duration: 3000,
      albumUri: "spotify:album:al3",
      artists: [{ uri: "spotify:artist:a3", name: "Artist 3" }],
    });
  });

  test("unwraps nested list nodes and keeps the outer uid", () => {
    const node = { uid: "row-1", itemV2: { data: track(1) } };
    const found = entity(node);
    expect(found.uri).toBe("spotify:track:t1");
    expect(found.uid).toBe("row-1");
  });

  test("uses the wrapper uri when the inner node has none", () => {
    const found = entity({ uri: "spotify:playlist:p1", content: { data: { name: "Inner" } } });
    expect(found).toMatchObject({ type: "playlist", uri: "spotify:playlist:p1", title: "Inner" });
  });

  test("names artists from their profile", () => {
    expect(entity(artist(2))).toMatchObject({
      type: "artist",
      title: "Artist 2",
      subtitle: "Artist",
      image: "https://images.example/a2/300",
    });
  });

  test("falls back from artists to owner, publisher and kind label", () => {
    expect(entity(playlist(2)).subtitle).toBe("Owner Name");
    expect(entity({ uri: "spotify:show:s", name: "Show", publisher: { name: "Pub" } }).subtitle).toBe("Pub");
    expect(entity({ uri: "spotify:album:x", name: "Bare" }).subtitle).toBe("Album");
  });

  test("turns a mix description into its subtitle", () => {
    const mix = entity(playlist(2, { format: "daily-mix", description: "<p>Made for <b>you</b></p>" }));
    expect(mix.mix).toBe(true);
    expect(mix.subtitle).toBe("Made for you");
  });

  test("keeps the byline when a mix has no usable description", () => {
    expect(entity(playlist(2, { format: "daily-mix", description: "<p></p>" })).subtitle).toBe("Owner Name");
  });

  test("counts songs in a liked songs collection", () => {
    expect(entity({ uri: "spotify:user:me:collection", name: "Liked Songs", count: 42 })).toMatchObject({
      type: "collection",
      subtitle: "42 songs",
    });
  });

  test("recognises user folders", () => {
    expect(entity({ uri: "spotify:user:me:folder:f1", name: "Folder" })).toMatchObject({
      type: "folder",
      subtitle: "Folder",
    });
  });

  test("reads covers from every known location", () => {
    const viaImages = entity({ uri: "spotify:playlist:p", name: "N", images: { items: [{ sources: sources("i") }] } });
    const viaVisuals = entity({ uri: "spotify:artist:a", profile: { name: "A" }, visuals: { avatarImage: { sources: sources("v") } } });
    const viaPodcast = entity({ uri: "spotify:episode:e", name: "E", podcastV2: { data: { coverArt: { sources: sources("p") } } } });
    expect(viaImages.image).toBe("https://images.example/i/300");
    expect(viaVisuals.image).toBe("https://images.example/v/300");
    expect(viaPodcast.image).toBe("https://images.example/p/300");
  });

  test("rejects nodes that cannot be shown", () => {
    expect(entity(null)).toBeNull();
    expect(entity({})).toBeNull();
    expect(entity({ uri: "spotify:track:x" })).toBeNull();
    expect(entity({ uri: "spotify:nothing:x", name: "Unknown" })).toBeNull();
    expect(entity({ uri: 42, name: "Bad uri" })).toBeNull();
  });

  test("entities drops unusable nodes and tolerates missing lists", () => {
    expect(entities([track(1), { nothing: true }, null])).toHaveLength(1);
    expect(entities(undefined)).toEqual([]);
  });

  test("unwrap stops after six levels", () => {
    let node = { name: "deep" };
    for (let level = 0; level < 8; level++) node = { data: node };
    expect(unwrap(node).name).toBeUndefined();
    let shallow = { name: "near" };
    for (let level = 0; level < 5; level++) shallow = { data: shallow };
    expect(unwrap(shallow).name).toBe("near");
  });

  test("headOf explains incomplete pages", () => {
    expect(headOf(album(1), "spotify:album:al1").title).toBe("Album 1");
    expect(() => headOf({}, "spotify:album:al1")).toThrow("Spotify returned an incomplete page");
  });
});

describe("profiles", () => {
  test("keeps only secure images and entries with a uri", () => {
    const found = profileEntities([
      { uri: "spotify:user:u1", name: "One", image_url: "spotify:image:zz" },
      { uri: "spotify:user:u2", name: "Two", image_url: "http://insecure.example/x.jpg" },
      { uri: "spotify:user:u3", name: "Three", image_url: "https://images.example/3.jpg" },
      { name: "No uri" },
    ]);
    expect(found.map((item) => [item.uri, item.image])).toEqual([
      ["spotify:user:u1", "https://i.scdn.co/image/zz"],
      ["spotify:user:u2", null],
      ["spotify:user:u3", "https://images.example/3.jpg"],
    ]);
    expect(profileEntities(undefined)).toEqual([]);
  });
});

describe("sections", () => {
  test("populated drops empty sections", () => {
    expect(populated([section("A", [1]), section("B", [])])).toEqual([{ title: "A", items: [1] }]);
  });

  test("labelOf prefers the transformed label", () => {
    expect(labelOf({ title: { transformedLabel: "Good evening", translatedBaseText: "Hello" } })).toBe("Good evening");
    expect(labelOf({ title: { translatedBaseText: "Hello" } })).toBe("Hello");
    expect(labelOf({ title: {} })).toBe("");
    expect(labelOf(undefined)).toBe("");
  });
});
