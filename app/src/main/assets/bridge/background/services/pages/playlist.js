import { entities, entity } from "../../model/entity.js";
import { plainText } from "../../model/text.js";
import { fetchPlaylist } from "../../spotify/operations.js";

const PAGE_SIZE = 100;

export const createPlaylistPage =
  ({ query, likes, saved, account }) =>
  async (uri, offset) => {
    const found = await fetchPlaylist(query, uri, offset, PAGE_SIZE);
    const head = entity({ ...found, uri });
    const [isSaved, username, tracks] = await Promise.all([
      saved.isSaved(uri),
      account.username(),
      likes.mark(entities(found.content.items)),
    ]);
    return {
      type: "playlist",
      title: found.name,
      subtitle: head ? head.subtitle : "",
      image: head ? head.image : null,
      full: head ? head.full : null,
      context: uri,
      saved: isSaved,
      editable: Boolean(found.currentUserCapabilities?.canEditItems),
      owned: found.ownerV2?.data?.username === username,
      description: found.description ? plainText(found.description) : "",
      tracks,
      total: found.content.totalCount,
      next: offset + found.content.items.length,
      sections: [],
    };
  };
