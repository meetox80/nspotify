import { typeOf } from "../model/uri.js";

export const createSaved = ({ query, likes, library, rootlist, replay }) => {
  const isSaved = async (uri) => {
    try {
      if (typeOf(uri) === "playlist") return await library.hasPlaylist(uri);
      const [saved] = await likes.state([uri]);
      return saved;
    } catch (error) {
      console.warn("saved state", error);
      return false;
    }
  };

  const savePlaylist = async (uri, on) => {
    if ((await library.hasPlaylist(uri)) === on) return;
    await (on ? rootlist.add(uri) : rootlist.remove(uri));
  };

  const like = async ({ uri, on }) => {
    if (typeOf(uri) === "playlist") await savePlaylist(uri, on);
    else await query(on ? "addToLibrary" : "removeFromLibrary", { libraryItemUris: [uri] });
    await replay();
  };

  return { isSaved, handlers: { like } };
};
