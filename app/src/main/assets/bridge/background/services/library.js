import { entity } from "../model/entity.js";

const FEATURES = ["LIKED_SONGS", "YOUR_EPISODES_V2"];
const LISTING_PAGE = 50;
const SEARCH_PAGE = 200;

const summarize = (options) => (options || []).map(({ id, name }) => ({ id, name }));

export const createLibrary = ({ query, account }) => {
  const list = async ({ folder = null, filter = null, offset = 0, text = "", order = null }) => {
    const data = await query("libraryV3", {
      filters: filter ? [filter] : [],
      order,
      textFilter: text,
      features: FEATURES,
      limit: LISTING_PAGE,
      offset,
      flatten: false,
      expandedFolders: [],
      folderUri: folder,
      includeFoldersWhenFlattening: true,
    });
    const found = data.me.libraryV3;
    const username = await account.username();
    const items = found.items.map((entry) => {
      const item = entity(entry);
      if (item) {
        item.pinned = Boolean(entry.pinned);
        item.owned = item.owner === username;
      }
      return item;
    });
    return {
      items: items.filter(Boolean),
      filters: summarize(found.availableFilters),
      orders: summarize(found.availableSortOrders),
      total: found.totalCount,
      next: offset + found.items.length,
    };
  };

  const findPlaylist = async (uri, text = "") => {
    for (let offset = 0, total = 1; offset < total; offset += SEARCH_PAGE) {
      const data = await query("libraryV3", {
        filters: ["Playlists"],
        order: null,
        textFilter: text,
        features: FEATURES,
        limit: SEARCH_PAGE,
        offset,
        flatten: true,
        expandedFolders: [],
        folderUri: null,
        includeFoldersWhenFlattening: false,
      });
      const found = data.me.libraryV3;
      const match = (found.items || []).find((entry) => entity(entry)?.uri === uri);
      if (match) return match;
      total = found.totalCount;
    }
    return null;
  };

  const hasPlaylist = async (uri) => Boolean(await findPlaylist(uri));

  return { findPlaylist, hasPlaylist, handlers: { library: list } };
};
