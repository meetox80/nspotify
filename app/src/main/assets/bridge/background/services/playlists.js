import { entity } from "../model/entity.js";
import { plainText } from "../model/text.js";
import { idOf } from "../model/uri.js";
import { BridgeError } from "../util/errors.js";
import { listChanges, newPlaylist, updateListAttributes } from "../spotify/changes.js";
import { fetchPlaylist } from "../spotify/operations.js";

const PRIVATE_LEVEL = "BLOCKED";
const PUBLIC_LEVEL = "VIEWER";
const VISIBLE_LEVELS = new Set([PUBLIC_LEVEL, "CONTRIBUTOR"]);
const EDITABLE_PAGE = 200;
const BOTTOM = { moveType: "BOTTOM_OF_PLAYLIST", fromUid: null };

export const createPlaylists = ({ query, client, spclient, rootlist, library }) => {
  const permissionUrl = async (uri) =>
    `${await spclient()}/playlist-permission/v1/playlist/${idOf(uri)}/permission/base`;

  const changePlaylist = async (uri, operation) =>
    client.post(`${await spclient()}/playlist/v2/playlist/${idOf(uri)}/changes`, listChanges([operation]));

  const setPrivate = async ({ uri, on }) => {
    if (on) await rootlist.setPublished(uri, false);
    const url = await permissionUrl(uri);
    const current = await client.get(url);
    await client.post(url, { ...current, permissionLevel: on ? PRIVATE_LEVEL : PUBLIC_LEVEL });
  };

  const libraryEntry = async (uri, name) => {
    const narrowed = name ? await library.findPlaylist(uri, name) : null;
    return narrowed || library.findPlaylist(uri);
  };

  const playlistState = async ({ uri, name }) => {
    const [permission, published, entry] = await Promise.all([
      permissionUrl(uri).then((url) => client.get(url)),
      rootlist.published(uri),
      libraryEntry(uri, name),
    ]);
    return {
      private: !VISIBLE_LEVELS.has(permission.permissionLevel),
      published,
      pinned: entry ? Boolean(entry.pinned) : null,
    };
  };

  const addToPlaylist = async ({ playlist, uris }) => {
    await query("addToPlaylist", { playlistUri: playlist, playlistItemUris: uris, newPosition: BOTTOM });
  };

  const editablePlaylists = async ({ uri }) => {
    const data = await query("editablePlaylists", {
      offset: 0,
      limit: EDITABLE_PAGE,
      textFilter: "",
      folderUri: null,
      uris: [uri],
    });
    const items = data.me.editablePlaylists.items.map((entry) => {
      const item = entity(entry.item);
      return item?.type === "playlist" ? { ...item, added: Boolean(entry.curates) } : null;
    });
    return { items: items.filter(Boolean) };
  };

  const createPlaylist = async ({ name, uris = [] }) => {
    const made = await client.post(`${await spclient()}/playlist/v2/playlist`, newPlaylist(name));
    if (!made?.uri) throw new BridgeError("Spotify didn't create the playlist");
    await rootlist.add(made.uri);
    if (uris.length) await addToPlaylist({ playlist: made.uri, uris });
    return { uri: made.uri };
  };

  const playlistDescription = async ({ uri }) => {
    const found = await fetchPlaylist(query, uri, 0, 1);
    return { description: found.description ? plainText(found.description) : "" };
  };

  return {
    editablePlaylists,
    createPlaylist,
    addToPlaylist,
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
      await changePlaylist(uri, updateListAttributes({ name, description }));
    },
    deletePlaylist: async ({ uri }) => {
      await rootlist.remove(uri);
    },
    pin: async ({ uri, on }) => {
      await query(on ? "pinLibraryItem" : "unpinLibraryItem", { pinnableItemUri: uri });
    },
    playlistState,
    playlistDescription,
    setPrivate,
    setPublished: ({ uri, on }) => rootlist.setPublished(uri, on),
  };
};
