const native = browser.runtime.connectNative("bridge");
const DESKTOP_HEADERS = ["authorization", "client-token", "spotify-app-version", "app-platform", "user-agent"];
const headers = {};
let mainScript = null;
let webDevice = null;
let hashes = null;
let hashScript = null;
let username = null;
let form = null;

const send = (message) => native.postMessage(message);
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

const waitFor = async (ready, attempts = 75, failure = "Spotify isn't ready yet") => {
  for (let attempt = 0; attempt < attempts && !ready(); attempt++) await sleep(200);
  if (!ready()) throw new Error(failure);
};

const signedIn = async () => Boolean(await browser.cookies.get({ url: "https://open.spotify.com/", name: "sp_dc" }));

const publishSession = async () => {
  const value = await signedIn();
  send({ event: "session", signedIn: value });
  if (value) connect();
  else disconnect();
};

browser.cookies.onChanged.addListener(({ cookie }) => {
  if (cookie.name === "sp_dc") {
    username = null;
    publishSession();
  }
});

browser.webRequest.onBeforeSendHeaders.addListener(
  (details) => {
    if (details.tabId >= 0) {
      const found = {};
      for (const header of details.requestHeaders) {
        const name = header.name.toLowerCase();
        if (DESKTOP_HEADERS.includes(name)) found[name] = header.value;
      }
      if (found.authorization && found.authorization.startsWith("Bearer ")) {
        const fresh = headers.authorization !== found.authorization;
        Object.assign(headers, found);
        if (fresh) connect();
      }
      return {};
    }
    const list = details.requestHeaders.filter((h) => !["origin", "referer", "user-agent"].includes(h.name.toLowerCase()));
    list.push({ name: "Origin", value: "https://open.spotify.com" });
    list.push({ name: "Referer", value: "https://open.spotify.com/" });
    list.push({ name: "User-Agent", value: headers["user-agent"] || navigator.userAgent });
    return { requestHeaders: list };
  },
  { urls: ["https://*.spotify.com/*", "wss://*.spotify.com/*"] },
  ["blocking", "requestHeaders"],
);

browser.webRequest.onBeforeRequest.addListener(
  (details) => {
    if (/\/web-player\.[0-9a-f]+\.js$/.test(details.url)) mainScript = details.url;
  },
  { urls: ["https://open.spotifycdn.com/cdn/build/web-player/*"] },
);

browser.webRequest.onBeforeRequest.addListener(
  (details) => {
    const raw = details.requestBody && details.requestBody.raw;
    if (details.tabId < 0 || !raw || !raw[0] || !raw[0].bytes) return;
    let stream = new Blob(raw.map((part) => part.bytes)).stream();
    const head = new Uint8Array(raw[0].bytes.slice(0, 2));
    if (head[0] === 0x1f && head[1] === 0x8b) stream = stream.pipeThrough(new DecompressionStream("gzip"));
    new Response(stream).json().then((body) => {
      if (body.device && body.device.device_id) {
        webDevice = body.device.device_id;
        send({ event: "ready" });
      }
    }).catch((error) => console.warn("device registration", error));
  },
  { urls: ["https://*.spotify.com/track-playback/v1/devices"] },
  ["requestBody"],
);

const api = async (url, body, method = "POST", extra = {}) => {
  await waitFor(() => headers.authorization, 100);
  const sent = { accept: "application/json", "content-type": "application/json;charset=UTF-8", ...extra };
  for (const name of DESKTOP_HEADERS) if (headers[name] && name !== "user-agent") sent[name] = headers[name];
  const response = await fetch(url, { method, headers: sent, body: body === undefined ? undefined : JSON.stringify(body) });
  if (response.status === 401) {
    delete headers.authorization;
    send({ event: "expired" });
    throw new Error("Session expired, reconnecting");
  }
  if (response.status === 429) throw new Error("Spotify is rate limiting. Try again in a moment.");
  if (!response.ok) throw Object.assign(new Error(`Spotify returned ${response.status}`), { status: response.status });
  const type = response.headers.get("content-type") || "";
  return type.includes("json") ? response.json() : null;
};

const collect = (source) => {
  for (const match of source.matchAll(/"([A-Za-z0-9_]+)","(?:query|mutation)","([0-9a-f]{64})"/g)) hashes[match[1]] = match[2];
};

const chunkUrls = (source, base) => {
  const start = source.indexOf("u.u=e=>");
  const end = source.indexOf('+".js"', start);
  if (start < 0 || end < 0) return [];
  const maps = [...source.slice(start, end).matchAll(/\{(\d+:"[^{}]*)\}/g)].map(
    (match) => new Map([...match[1].matchAll(/(\d+):"([^"]*)"/g)].map((pair) => [pair[1], pair[2]])),
  );
  if (maps.length < 2) return [];
  return [...maps[1]].map(([id, hash]) => ({ name: maps[0].get(id) || id, url: `${base}${maps[0].get(id) || id}.${hash}.js` }));
};

let loading = null;

const loadHashes = async (operation) => {
  await waitFor(() => mainScript, 100);
  if (hashScript !== mainScript) {
    const stored = (await browser.storage.local.get("hashes")).hashes;
    hashes = stored && stored.script === mainScript ? stored.values : {};
    hashScript = mainScript;
  }
  if (hashes[operation]) return;
  const main = await (await fetch(mainScript)).text();
  collect(main);
  const chunks = chunkUrls(main, mainScript.slice(0, mainScript.lastIndexOf("/") + 1));
  const likely = /xpui-routes-(search|album|artist|playlist|your-library|profile)/;
  for (const group of [chunks.filter((c) => likely.test(c.name)), chunks.filter((c) => !likely.test(c.name))]) {
    for (let index = 0; index < group.length; index += 8) {
      await Promise.all(group.slice(index, index + 8).map(async (chunk) => {
        const response = await fetch(chunk.url);
        if (response.ok) collect(await response.text());
      }));
    }
    if (hashes[operation]) break;
  }
  await browser.storage.local.set({ hashes: { script: mainScript, values: hashes } });
};

const query = async (operationName, variables) => {
  while (loading) await loading.catch(() => {});
  if (!hashes || !hashes[operationName] || hashScript !== mainScript) {
    loading = loadHashes(operationName).finally(() => (loading = null));
    await loading;
  }
  if (!hashes[operationName]) throw new Error(`Spotify no longer offers ${operationName}`);
  const result = await api("https://api-partner.spotify.com/pathfinder/v2/query", {
    variables,
    operationName,
    extensions: { persistedQuery: { version: 1, sha256Hash: hashes[operationName] } },
  });
  if (!result.data) throw new Error((result.errors && result.errors[0] && result.errors[0].message) || "Empty answer from Spotify");
  return result.data;
};

const section = (title, items) => ({ title, items });

const savedState = async (uris) => {
  const data = await query("areEntitiesInLibrary", { uris });
  return data.lookup.flat().map((entry) => Boolean(entry && entry.data && entry.data.saved));
};

const markLiked = async (items) => {
  const tracks = items.filter((item) => item.type === "track");
  for (let index = 0; index < tracks.length; index += 50) {
    const chunk = tracks.slice(index, index + 50);
    try {
      const saved = await savedState(chunk.map((item) => item.uri));
      chunk.forEach((item, position) => (item.liked = saved[position]));
    } catch (error) {
      console.warn("liked state", error);
    }
  }
  return items;
};

const isSaved = async (uri) => {
  try {
    if (uri.split(":")[1] === "playlist") return await hasPlaylist(uri);
    return (await savedState([uri]))[0];
  } catch (error) {
    console.warn("saved state", error);
    return false;
  }
};

const home = async () => {
  const cookie = await browser.cookies.get({ url: "https://open.spotify.com/", name: "sp_t" });
  const data = await query("home", {
    homeEndUserIntegration: "INTEGRATION_WEB_PLAYER",
    includeHomeChapterVideoCards: false,
    timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
    sp_t: cookie ? cookie.value : "",
    facet: "",
    sectionItemsLimit: 10,
    includeEpisodeContentRatingsV2: false,
  });
  const sections = data.home.sectionContainer.sections.items.map((item) => {
    const title = item.data && item.data.title;
    return section(title ? title.transformedLabel || title.translatedBaseText || "" : "", entities(item.sectionItems && item.sectionItems.items));
  });
  const greeting = data.home.greeting;
  return {
    title: greeting ? greeting.transformedLabel || greeting.translatedBaseText : "Home",
    sections: sections.filter((s) => s.items.length),
  };
};

const search = async ({ term }) => {
  const data = await query("searchDesktop", {
    searchTerm: term,
    offset: 0,
    limit: 20,
    numberOfTopResults: 5,
    includeAudiobooks: false,
    includeArtistHasConcertsField: false,
    includePreReleases: false,
    includeAlbumPreReleases: false,
    includeAuthors: false,
    includeEpisodeContentRatingsV2: false,
  });
  const found = data.searchV2;
  const of = (key) => entities(found[key] && found[key].items);
  const result = {
    sections: [
      section("Top results", entities(found.topResultsV2 && found.topResultsV2.itemsV2).slice(0, 4)),
      section("Songs", of("tracksV2").slice(0, 8)),
      section("Artists", of("artists")),
      section("Albums", of("albumsV2")),
      section("Playlists", of("playlists")),
      section("Podcasts", of("podcasts")),
    ].filter((s) => s.items.length),
  };
  await markLiked(result.sections.flatMap((s) => s.items));
  return result;
};

const library = async ({ folder = null, filter = null, offset = 0, text = "", order = null }) => {
  const data = await query("libraryV3", {
    filters: filter ? [filter] : [],
    order,
    textFilter: text,
    features: ["LIKED_SONGS", "YOUR_EPISODES_V2"],
    limit: 50,
    offset,
    flatten: false,
    expandedFolders: [],
    folderUri: folder,
    includeFoldersWhenFlattening: true,
  });
  const found = data.me.libraryV3;
  const mine = await me();
  const items = found.items.map((entry) => {
    const item = entity(entry);
    if (item) {
      item.pinned = Boolean(entry.pinned);
      item.owned = item.owner === mine;
    }
    return item;
  });
  const orders = (found.availableSortOrders || []).map((value) => ({ id: value.id, name: value.name }));
  const filters = (found.availableFilters || []).map((value) => ({ id: value.id, name: value.name }));
  return { items: items.filter(Boolean), filters, orders, total: found.totalCount, next: offset + found.items.length };
};

const me = async () => {
  if (!username) username = (await query("profileAttributes", {})).me.profile.username;
  return username;
};

const profile = async () => {
  const found = (await query("profileAttributes", {})).me.profile;
  return {
    name: found.name || found.username,
    image: image(found.avatar && found.avatar.sources),
    uri: `spotify:user:${found.username}`,
  };
};

const likedSongs = async (offset) => {
  const data = await query("fetchLibraryTracks", { offset, limit: 100 });
  const found = data.me.library.tracks;
  return {
    type: "collection",
    title: "Liked Songs",
    subtitle: `${found.totalCount} songs`,
    image: null,
    context: `spotify:user:${await me()}:collection`,
    tracks: entities(found.items).map((track) => ({ ...track, liked: true })),
    total: found.totalCount,
    next: offset + found.items.length,
    sections: [],
  };
};

const playlist = async (uri, offset) => {
  const data = await query("fetchPlaylist", {
    uri,
    offset,
    limit: 100,
    enableWatchFeedEntrypoint: false,
    includeEpisodeContentRatingsV2: false,
  });
  const found = data.playlistV2;
  const head = entity({ ...found, uri });
  return {
    type: "playlist",
    title: found.name,
    subtitle: head ? head.subtitle : "",
    image: head ? head.image : null,
    full: head ? head.full : null,
    context: uri,
    saved: await isSaved(uri),
    editable: Boolean(found.currentUserCapabilities && found.currentUserCapabilities.canEditItems),
    owned: Boolean(found.ownerV2 && found.ownerV2.data && found.ownerV2.data.username === (await me())),
    description: found.description ? plain(found.description) : "",
    tracks: await markLiked(entities(found.content.items)),
    total: found.content.totalCount,
    next: offset + found.content.items.length,
    sections: [],
  };
};

const album = async (uri, offset) => {
  const data = await query("getAlbum", { uri, locale: "", offset, limit: 100 });
  const found = data.albumUnion;
  const head = entity({ ...found, uri });
  const list = found.tracksV2 || found.tracks;
  const year = found.date && found.date.isoString ? ` · ${found.date.isoString.slice(0, 4)}` : "";
  return {
    type: "album",
    title: found.name,
    subtitle: `${head.subtitle}${year}`,
    image: head.image,
    full: head.full,
    artists: head.artists,
    context: uri,
    saved: await isSaved(uri),
    tracks: await markLiked(entities(list.items).map((track) => ({ ...track, image: head.image, albumUri: uri }))),
    total: list.totalCount,
    next: offset + list.items.length,
    sections: [],
  };
};

const artist = async (uri) => {
  const data = await query("queryArtistOverview", { uri, locale: "", preReleaseV2: false, includePrerelease: false });
  const found = data.artistUnion;
  const head = entity({ ...found, uri });
  const discography = found.discography || {};
  const related = found.relatedContent && found.relatedContent.relatedArtists;
  const listeners = found.stats && found.stats.monthlyListeners;
  const tracks = await markLiked(entities(discography.topTracks && discography.topTracks.items));
  return {
    type: "artist",
    title: head.title,
    subtitle: listeners ? `${listeners.toLocaleString("en")} monthly listeners` : "",
    image: head.image,
    full: head.full,
    context: uri,
    saved: await isSaved(uri),
    verified: Boolean(found.profile && found.profile.verified),
    biography: plain((found.profile && found.profile.biography && found.profile.biography.text) || ""),
    tracks,
    total: tracks.length,
    next: tracks.length,
    sections: [
      section("Popular releases", entities(discography.popularReleasesAlbums && discography.popularReleasesAlbums.items)),
      section("Albums", entities(discography.albums && discography.albums.items)),
      section("Singles and EPs", entities(discography.singles && discography.singles.items)),
      section("Fans also like", entities(related && related.items)),
    ].filter((s) => s.items.length),
  };
};

const openPage = async ({ uri, offset = 0 }) => {
  const parts = uri.split(":");
  if (parts[1] === "collection" || parts[3] === "collection") return likedSongs(offset);
  if (parts[1] === "playlist" || parts[3] === "playlist") return playlist(uri, offset);
  if (parts[1] === "album") return album(uri, offset);
  if (parts[1] === "artist") return artist(uri);
  if (parts[1] === "show") return show(uri, offset);
  if (parts[1] === "user") return person(uri);
  if (parts[1] === "episode") return episode(uri);
  throw new Error("This can't be opened yet");
};

let socket = null;
let connectionId = null;
let cluster = null;
let pinger = null;
let observerId = null;
let spclient = null;
let connecting = false;
let failures = 0;
const known = new Map();
let watched = true;

const playingIn = (value) =>
  Boolean(value && value.player_state && value.player_state.is_playing && !value.player_state.is_paused);

let sounding = false;

const idle = () => !watched && !sounding && !playingIn(cluster);

const BLOCK_SETS = { artist: "artistban", track: "ban" };
let blocked = new Set();
let handled = null;

const collection = async (path, body) => {
  await waitFor(() => spclient);
  return api(`${spclient}/collection/v2/${path}`, { username: await me(), ...body }, "POST", { "content-type": "application/json" });
};

const publishBlocked = () => send({ event: "blocked", uris: [...blocked] });

const loadBlocked = async () => {
  const found = new Set();
  for (const set of Object.values(BLOCK_SETS)) {
    let token;
    do {
      const page = await collection("paging", { set, pagination_token: token });
      for (const item of page.items || []) found.add(item.uri);
      token = page.next_page_token;
    } while (token);
  }
  blocked = found;
  publishBlocked();
};

const isBlocked = (track) =>
  blocked.has(track.uri) || Boolean(track.metadata && blocked.has(track.metadata.artist_uri));

const skipBlocked = async (next) => {
  const state = next.player_state || {};
  if (!state.track || !playingIn(next) || next.active_device_id !== webDevice || !isBlocked(state.track)) return;
  if (handled === state.playback_id) return;
  handled = state.playback_id;
  const allowed = (state.next_tracks || []).find((t) => /^spotify:(track|episode):/.test(t.uri) && !isBlocked(t));
  try {
    await command(allowed ? { endpoint: "skip_next", track: { uri: allowed.uri, uid: allowed.uid || "" } } : { endpoint: "pause" });
  } catch (error) {
    handled = null;
    console.warn("blocked", error);
  }
};

const block = async ({ uri, on }) => {
  const kind = uri.split(":")[1];
  await collection("write", { set: BLOCK_SETS[kind], items: [on ? { uri } : { uri, is_removed: true }] });
  if (on) blocked.add(uri);
  else blocked.delete(uri);
  publishBlocked();
  if (on && kind === "artist") {
    await query("removeFromLibrary", { libraryItemUris: [uri] }).catch((error) => console.warn("unfollow", error));
  }
  if (cluster) await publishPlayer(cluster);
};

const resolve = async () => {
  const response = await fetch("https://apresolve.spotify.com/?type=dealer&type=spclient");
  const found = await response.json();
  spclient = `https://${found.spclient[0].replace(/:443$/, "")}`;
  return found.dealer[0];
};

const disconnect = () => {
  clearInterval(pinger);
  if (socket) {
    socket.onclose = null;
    socket.close();
  }
  socket = null;
  connectionId = null;
  cluster = null;
};

const rest = () => {
  const last = cluster;
  disconnect();
  cluster = last;
};

const reconnect = () => {
  rest();
  failures++;
  setTimeout(connect, Math.min(60000, 2000 * 2 ** failures));
};

const inflate = async (message) => {
  const payload = message.payloads && message.payloads[0];
  if (typeof payload !== "string") return payload;
  const bytes = Uint8Array.from(atob(payload), (c) => c.charCodeAt(0));
  let stream = new Blob([bytes]).stream();
  if (bytes[0] === 0x1f && bytes[1] === 0x8b) stream = stream.pipeThrough(new DecompressionStream("gzip"));
  return new Response(stream).json();
};

const connect = async () => {
  if (socket || connecting || idle() || !headers.authorization || !(await signedIn())) return;
  connecting = true;
  try {
    const dealer = await resolve();
    observerId = observerId || [...crypto.getRandomValues(new Uint8Array(20))].map((b) => b.toString(16).padStart(2, "0")).join("");
    socket = new WebSocket(`wss://${dealer}/?access_token=${encodeURIComponent(headers.authorization.slice(7))}`);
    socket.onclose = reconnect;
    socket.onmessage = async (event) => {
      const message = JSON.parse(event.data);
      const id = message.headers && message.headers["Spotify-Connection-Id"];
      try {
        if (id) {
          connectionId = id;
          await register();
          failures = 0;
        } else if (message.uri && message.uri.startsWith("hm://connect-state/v1/cluster")) {
          const update = await inflate(message);
          if (update && update.cluster) await publishPlayer(update.cluster);
        }
      } catch (error) {
        console.warn("player state", error);
      }
    };
    pinger = setInterval(() => socket && socket.readyState === 1 && socket.send('{"type":"ping"}'), 30000);
    loadBlocked()
      .then(() => cluster && skipBlocked(cluster))
      .catch((error) => console.warn("blocked", error));
  } catch (error) {
    console.warn("dealer", error);
    reconnect();
  } finally {
    connecting = false;
  }
};

const register = async () => {
  const state = await api(
    `${spclient}/connect-state/v1/devices/hobs_${observerId}`,
    {
      member_type: "CONNECT_STATE",
      device: { device_info: { capabilities: { can_be_player: false, hidden: true, needs_full_player_state: true } } },
    },
    "PUT",
    { "x-spotify-connection-id": connectionId },
  );
  await publishPlayer(state);
};

const picture = (value) => (value && value.startsWith("spotify:image:") ? `https://i.scdn.co/image/${value.slice(14)}` : value || null);

const details = async (tracks) => {
  const missing = [...new Set(tracks.map((t) => t.uri))].filter((uri) => uri.startsWith("spotify:track:") && !known.has(uri));
  if (missing.length) {
    const data = await query("decorateContextTracks", { uris: missing });
    for (const found of entities(data.tracks)) known.set(found.uri, found);
  }
  return tracks.map((track) => {
    const meta = track.metadata || {};
    const found = known.get(track.uri);
    return {
      type: track.uri.split(":")[1],
      uri: track.uri,
      uid: track.uid || null,
      title: (found && found.title) || meta.title || "",
      subtitle: (found && found.subtitle) || meta.artist_name || meta.album_title || "",
      image: (found && found.image) || picture(meta.image_large_url || meta.image_url),
      duration: (found && found.duration) || Number(meta.duration || 0),
      albumUri: (found && found.albumUri) || meta.album_uri || null,
      explicit: Boolean((found && found.explicit) || meta.is_explicit === "true"),
      artists: (found && found.artists) || [],
    };
  });
};

let published = 0;

const publishPlayer = async (next) => {
  if (!next) return;
  cluster = next;
  const sequence = ++published;
  skipBlocked(next);
  if (!watched) {
    if (idle()) rest();
    return;
  }
  const state = next.player_state || {};
  const current = state.track && state.track.uri && state.track.uri.startsWith("spotify:") ? state.track : null;
  const upcoming = (state.next_tracks || []).filter((t) => /^spotify:(track|episode):/.test(t.uri) && !isBlocked(t)).slice(0, 30);
  const tracks = await details(current ? [current, ...upcoming] : upcoming);
  const track = current ? tracks.shift() : null;
  await markLiked(track ? [track, ...tracks] : tracks);
  if (sequence !== published) return;
  const playing = Boolean(state.is_playing && !state.is_paused);
  const elapsed = playing ? Math.max(0, Date.now() - Number(state.timestamp || Date.now())) : 0;
  const options = state.options || {};
  const active = next.active_device_id && next.devices && next.devices[next.active_device_id];
  const devices = Object.entries(next.devices || {})
    .filter(([, device]) => !(device.capabilities && device.capabilities.hidden))
    .map(([id, device]) => ({
      id,
      name: device.name,
      kind: String(device.device_type || "").toLowerCase(),
      active: id === next.active_device_id,
      here: id === webDevice,
      volume: Number(device.volume || 0) / 65535,
      adjustable: !(device.capabilities && device.capabilities.disable_volume),
    }));
  send({
    event: "player",
    devices,
    track,
    playing,
    position: Number(state.position_as_of_timestamp || 0) + elapsed,
    duration: Number(state.duration || 0),
    shuffle: Boolean(options.shuffling_context),
    repeat: options.repeating_track ? "track" : options.repeating_context ? "context" : "off",
    context: state.context_uri || null,
    queue: tracks,
    device: active ? active.name : null,
    local: !next.active_device_id || next.active_device_id === webDevice,
  });
};

const target = async () => {
  await waitFor(() => webDevice && spclient, 75, "The player isn't ready yet");
  return webDevice;
};

const transfer = async ({ device, paused = "restore" }) => {
  const self = await target();
  const from = (cluster && cluster.active_device_id) || self;
  await api(`${spclient}/connect-state/v1/connect/transfer/from/${from}/to/${device || self}`, {
    transfer_options: { restore_paused: paused },
  });
};

const gone = (error) => error.status === 404 || error.status === 410;

const deliver = (from, to, body) =>
  api(`${spclient}/connect-state/v1/player/command/from/${from}/to/${to}`, { command: body });

const command = async (body) => {
  let from = await target();
  const active = cluster && cluster.active_device_id;
  const to = active && cluster.devices && cluster.devices[active] ? active : from;
  try {
    return await deliver(from, to, body);
  } catch (error) {
    if (!gone(error)) throw error;
  }
  if (to !== from) {
    try {
      return await deliver(from, from, body);
    } catch (error) {
      if (!gone(error)) throw error;
    }
  }
  webDevice = null;
  send({ event: "expired" });
  from = await target();
  return deliver(from, from, body);
};

const origins = { album: "album", playlist: "playlist", artist: "artist", show: "show", episode: "episode" };

const play = async ({ context, track = null, uid = null, shuffle = null }) => {
  const options = {};
  if (track) options.skip_to = uid ? { track_uri: track, track_uid: uid } : { track_uri: track };
  if (shuffle !== null) options.player_options_override = { shuffling_context: shuffle };
  await command({
    endpoint: "play",
    context: { uri: context, url: `context://${context}` },
    play_origin: { feature_identifier: origins[context.split(":")[1]] || "harmony", view_uri: context },
    options,
  });
};

const methods = {
  profile,
  home,
  search,
  library,
  open: openPage,
  play,
  pause: () => command({ endpoint: "pause" }),
  resume: () => command({ endpoint: "resume" }),
  next: () => command({ endpoint: "skip_next" }),
  previous: () => command({ endpoint: "skip_prev" }),
  skipTo: ({ uri, uid }) => command({ endpoint: "skip_next", track: { uri, uid: uid || "" } }),
  seek: ({ position }) => command({ endpoint: "seek_to", value: Math.round(position) }),
  shuffle: ({ on }) => command({ endpoint: "set_shuffling_context", value: on }),
  repeat: async ({ mode }) => {
    await command({ endpoint: "set_repeating_context", value: mode !== "off" });
    await command({ endpoint: "set_repeating_track", value: mode === "track" });
  },
  enqueue: ({ uri }) => command({ endpoint: "add_to_queue", track: { uri } }),
  transfer,
  playHere: () => transfer({ paused: "resume" }),
  like: async ({ uri, on }) => {
    if (uri.split(":")[1] === "playlist") await savePlaylist(uri, on);
    else await query(on ? "addToLibrary" : "removeFromLibrary", { libraryItemUris: [uri] });
    if (cluster) await publishPlayer(cluster);
  },
  block,
  sounding: async ({ on }) => {
    sounding = on;
    if (on) await connect();
    else if (idle()) rest();
  },
  watch: async ({ on }) => {
    watched = on;
    if (!on) {
      if (idle()) rest();
    } else if (socket) {
      if (cluster) await publishPlayer(cluster);
    } else if (headers.authorization && (await signedIn())) {
      failures = 0;
      try {
        await query("profileAttributes", {});
      } catch (error) {
        console.warn("watch", error);
      }
      await connect();
    }
  },
  form: async ({ values, click }) => form && form.postMessage({ values, click }),
  refresh: async () => {
    await publishSession();
    if (cluster) await publishPlayer(cluster);
  },
  equalizer: (settings) => browser.storage.local.set({ equalizer: settings }),
  equalizerState: async () => (await browser.storage.local.get("equalizer")).equalizer || {},
};

native.onMessage.addListener(async ({ id, method, params }) => {
  try {
    send({ id, result: (await methods[method](params || {})) || {} });
  } catch (error) {
    console.warn(method, error);
    send({ id, error: error.message });
  }
});

browser.runtime.onConnect.addListener((port) => {
  if (port.name !== "form") return;
  form = port;
  port.onMessage.addListener((state) => send({ event: "form", ...state }));
  port.onDisconnect.addListener(() => {
    if (form === port) {
      form = null;
      send({ event: "form", gone: true });
    }
  });
});

publishSession();
