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

const findInLibrary = async (uri, text = "") => {
  for (let offset = 0, total = 1; offset < total; offset += 200) {
    const data = await query("libraryV3", {
      filters: ["Playlists"],
      order: null,
      textFilter: text,
      features: ["LIKED_SONGS", "YOUR_EPISODES_V2"],
      limit: 200,
      offset,
      flatten: true,
      expandedFolders: [],
      folderUri: null,
      includeFoldersWhenFlattening: false,
    });
    const found = data.me.libraryV3;
    const match = (found.items || []).find((entry) => {
      const item = entity(entry);
      return item && item.uri === uri;
    });
    if (match) return match;
    total = found.totalCount;
  }
  return null;
};

const hasPlaylist = async (uri) => Boolean(await findInLibrary(uri));

const rootlistEntry = async (uri) => {
  const found = await api(
    `${await spotifyHost()}/playlist/v2/user/${encodeURIComponent(await me())}/rootlist?decorate=revision,length,attributes,timestamp,owner,capabilities&bustCache=${Date.now()}`,
    undefined,
    "GET",
  );
  return ((found.contents && found.contents.items) || []).find((item) => item.uri === uri) || null;
};

const isOnProfile = (entry) => Boolean(entry && entry.attributes && entry.attributes.public);

const setProfilePublished = async (uri, on) => {
  if (isOnProfile(await rootlistEntry(uri)) === on) return;
  await changeRootlist({
    kind: "UPDATE_ITEM_ATTRIBUTES",
    updateItemAttributes: {
      newAttributes: { values: { public: on, formatAttributes: [], availableSignals: [] }, noValue: [] },
      item: { uri },
    },
  });
};

const permissionPath = async (uri) => `${await spotifyHost()}/playlist-permission/v1/playlist/${uri.split(":").pop()}/permission/base`;

const setPrivacy = async (uri, on) => {
  if (on) await setProfilePublished(uri, false);
  const path = await permissionPath(uri);
  const current = await api(path, undefined, "GET");
  await api(path, { ...current, permissionLevel: on ? "BLOCKED" : "VIEWER" });
};

const libraryEntry = async (uri, name) => {
  const narrowed = name ? await findInLibrary(uri, name) : null;
  return narrowed || findInLibrary(uri);
};

const playlistState = async (uri, name) => {
  const [permission, entry, library] = await Promise.all([
    permissionPath(uri).then((path) => api(path, undefined, "GET")),
    rootlistEntry(uri),
    libraryEntry(uri, name),
  ]);
  return {
    private: !["VIEWER", "CONTRIBUTOR"].includes(permission.permissionLevel),
    published: isOnProfile(entry),
    pinned: library ? Boolean(library.pinned) : null,
  };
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
  playlistState: ({ uri, name }) => playlistState(uri, name),
  playlistDescription: async ({ uri }) => {
    const data = await query("fetchPlaylist", {
      uri,
      offset: 0,
      limit: 1,
      enableWatchFeedEntrypoint: false,
      includeEpisodeContentRatingsV2: false,
    });
    const found = data.playlistV2;
    return { description: found.description ? plain(found.description) : "" };
  },
  setPrivate: ({ uri, on }) => setPrivacy(uri, on),
  setPublished: ({ uri, on }) => setProfilePublished(uri, on),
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
      const url = face && face.startsWith("https://") ? face : null;
      return entity({ uri: entry.uri, name: entry.name, images: { items: [{ sources: url ? [{ url }] : [] }] } });
    })
    .filter(Boolean);

const coverOf = async (uri) => {
  const data = await query("fetchPlaylist", {
    uri,
    offset: 0,
    limit: 1,
    enableWatchFeedEntrypoint: false,
    includeEpisodeContentRatingsV2: false,
  });
  const head = entity({ ...data.playlistV2, uri });
  return head ? head.image : null;
};

const withCovers = async (items) => {
  const covered = [];
  for (let index = 0; index < items.length; index += 8) {
    const batch = await Promise.all(
      items.slice(index, index + 8).map(async (item) => {
        if (item.image) return item;
        try {
          return { ...item, image: await coverOf(item.uri) };
        } catch (error) {
          console.warn("cover", error);
          return item;
        }
      }),
    );
    covered.push(...batch);
  }
  return covered;
};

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
      section("Public playlists", (await withCovers(named(found.public_playlists))).map((item) => ({ ...item, owned: own }))),
      section("Recently played artists", named(found.recently_played_artists)),
    ].filter((s) => s.items.length),
  };
};

Object.assign(methods, { connections });
