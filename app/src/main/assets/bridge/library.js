const PLAYLIST_SOURCE = { source: { client: "WEBPLAYER" } };

const spotifyHost = async () => {
  await waitFor(() => spclient);
  return spclient;
};

const newItem = (uri) => ({ uri, attributes: { timestamp: String(Date.now()), formatAttributes: [], availableSignals: [] } });

const listChanges = (ops) => ({
  deltas: [{ ops, info: PLAYLIST_SOURCE }],
  wantResultingRevisions: false,
  wantSyncResult: false,
  nonces: [],
});

const attributes = (values) => ({
  kind: "UPDATE_LIST_ATTRIBUTES",
  updateListAttributes: { newAttributes: { values: { ...values, formatAttributes: [], pictureSize: [] }, noValue: [] } },
});

const changeRootlist = async (op) =>
  api(`${await spotifyHost()}/playlist/v2/user/${encodeURIComponent(await me())}/rootlist/changes`, listChanges([op]));

const changePlaylist = async (uri, op) =>
  api(`${await spotifyHost()}/playlist/v2/playlist/${uri.split(":").pop()}/changes`, listChanges([op]));

const hasPlaylist = async (uri) => {
  for (let offset = 0, total = 1; offset < total; offset += 200) {
    const data = await query("libraryV3", {
      filters: ["Playlists"],
      order: null,
      textFilter: "",
      features: ["LIKED_SONGS", "YOUR_EPISODES_V2"],
      limit: 200,
      offset,
      flatten: true,
      expandedFolders: [],
      folderUri: null,
      includeFoldersWhenFlattening: false,
    });
    const found = data.me.libraryV3;
    if (entities(found.items).some((item) => item.uri === uri)) return true;
    total = found.totalCount;
  }
  return false;
};

const savePlaylist = async (uri, on) => {
  if ((await hasPlaylist(uri)) === on) return;
  await changeRootlist(
    on ? { kind: "ADD", add: { addFirst: true, items: [newItem(uri)] } } : { kind: "REM", rem: { itemsAsKey: true, items: [{ uri }] } },
  );
};

const bottom = { moveType: "BOTTOM_OF_PLAYLIST", fromUid: null };

const addTracks = async ({ playlist, uris }) => {
  await query("addToPlaylist", { playlistUri: playlist, playlistItemUris: uris, newPosition: bottom });
};

const editablePlaylists = async ({ uri }) => {
  const data = await query("editablePlaylists", { offset: 0, limit: 200, textFilter: "", folderUri: null, uris: [uri] });
  const found = data.me.editablePlaylists;
  const items = found.items.map((entry) => {
    const item = entity(entry.item);
    return item && item.type === "playlist" ? { ...item, added: Boolean(entry.curates) } : null;
  });
  return { items: items.filter(Boolean) };
};

const createPlaylist = async ({ name, uris = [] }) => {
  const made = await api(`${await spotifyHost()}/playlist/v2/playlist`, { ops: [attributes({ name })], info: PLAYLIST_SOURCE });
  if (!made || !made.uri) throw new Error("Spotify didn't create the playlist");
  await changeRootlist({ kind: "ADD", add: { addFirst: true, items: [newItem(made.uri)] } });
  if (uris.length) await addTracks({ playlist: made.uri, uris });
  return { uri: made.uri };
};

Object.assign(methods, {
  editablePlaylists,
  createPlaylist,
  addToPlaylist: addTracks,
  removeFromPlaylist: async ({ playlist, uid }) => {
    await query("removeFromPlaylist", { playlistUri: playlist, uids: [uid] });
  },
  moveInPlaylist: async ({ playlist, uid, other, after }) => {
    await query("moveItemsInPlaylist", {
      playlistUri: playlist,
      uids: [uid],
      newPosition: { moveType: after ? "AFTER_UID" : "BEFORE_UID", fromUid: other },
    });
  },
  editPlaylist: async ({ uri, name, description }) => {
    await changePlaylist(uri, attributes({ name, description }));
  },
  deletePlaylist: async ({ uri }) => {
    await changeRootlist({ kind: "REM", rem: { itemsAsKey: true, items: [{ uri }] } });
  },
  pin: async ({ uri, on }) => {
    await query(on ? "pinLibraryItem" : "unpinLibraryItem", { pinnableItemUri: uri });
  },
});

const topContent = async () => {
  const input = { offset: 0, limit: 10, sortBy: "AFFINITY", timeRange: "SHORT_TERM" };
  try {
    const data = await query("userTopContent", {
      includeTopArtists: true,
      topArtistsInput: input,
      includeTopTracks: true,
      topTracksInput: input,
    });
    const found = data.me.profile;
    return {
      artists: entities(found.topArtists && found.topArtists.items),
      tracks: await markLiked(entities(found.topTracks && found.topTracks.items)),
    };
  } catch (error) {
    console.warn("top content", error);
    return { artists: [], tracks: [] };
  }
};

const named = (list) =>
  (list || [])
    .map((entry) => {
      const face = picture(entry.image_url);
      return entity({ uri: entry.uri, name: entry.name, images: { items: [{ sources: face ? [{ url: face }] : [] }] } });
    })
    .filter(Boolean);

const connections = async ({ uri, kind }) => {
  const name = uri.split(":")[2];
  const found = await api(
    `${await spotifyHost()}/user-profile-view/v3/profile/${encodeURIComponent(name)}/${kind}?market=from_token`,
    undefined,
    "GET",
  );
  return { items: named(found && found.profiles) };
};

const person = async (uri) => {
  const name = uri.split(":")[2];
  const found = await api(
    `${await spotifyHost()}/user-profile-view/v3/profile/${encodeURIComponent(name)}?playlist_limit=50&artist_limit=10&episode_limit=10&market=from_token`,
    undefined,
    "GET",
  );
  const own = decodeURIComponent(name) === (await me());
  const top = own ? await topContent() : { artists: [], tracks: [] };
  const face = picture(found.image_url);
  let full = face;
  if (own) {
    const sources = (await query("profileAttributes", {})).me.profile.avatar;
    full = largest(sources && sources.sources) || face;
  }
  return {
    type: "user",
    title: found.name || name,
    subtitle: "",
    followers: found.followers_count || 0,
    following: found.following_count || 0,
    image: full,
    full,
    context: uri,
    tracks: top.tracks,
    total: top.tracks.length,
    next: top.tracks.length,
    sections: [
      section("Top artists this month", top.artists),
      section("Public playlists", named(found.public_playlists)),
      section("Recently played artists", named(found.recently_played_artists)),
    ].filter((s) => s.items.length),
  };
};

Object.assign(methods, { connections });
