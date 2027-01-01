import { entities } from "../../model/entity.js";

const PAGE_SIZE = 100;

export const createCollectionPage =
  ({ query, account }) =>
  async (uri, offset) => {
    const data = await query("fetchLibraryTracks", { offset, limit: PAGE_SIZE });
    const found = data.me.library.tracks;
    return {
      type: "collection",
      title: "Liked Songs",
      subtitle: `${found.totalCount} songs`,
      image: null,
      context: `spotify:user:${await account.username()}:collection`,
      tracks: entities(found.items).map((track) => ({ ...track, liked: true })),
      total: found.totalCount,
      next: offset + found.items.length,
      sections: [],
    };
  };
