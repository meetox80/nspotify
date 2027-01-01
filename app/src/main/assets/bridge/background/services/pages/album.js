import { entities, headOf } from "../../model/entity.js";

const PAGE_SIZE = 100;

const releaseYear = (found) => (found.date?.isoString ? ` · ${found.date.isoString.slice(0, 4)}` : "");

export const createAlbumPage =
  ({ query, likes, saved }) =>
  async (uri, offset) => {
    const data = await query("getAlbum", { uri, locale: "", offset, limit: PAGE_SIZE });
    const found = data.albumUnion;
    const head = headOf(found, uri);
    const list = found.tracksV2 || found.tracks;
    const [isSaved, tracks] = await Promise.all([
      saved.isSaved(uri),
      likes.mark(entities(list.items).map((track) => ({ ...track, image: head.image, albumUri: uri }))),
    ]);
    return {
      type: "album",
      title: found.name,
      subtitle: `${head.subtitle}${releaseYear(found)}`,
      image: head.image,
      full: head.full,
      artists: head.artists,
      context: uri,
      saved: isSaved,
      tracks,
      total: list.totalCount,
      next: offset + list.items.length,
      sections: [],
    };
  };
