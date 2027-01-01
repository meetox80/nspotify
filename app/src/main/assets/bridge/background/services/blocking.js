import { typeOf } from "../model/uri.js";

export const createBlocking = ({ blocklist, query, replay }) => ({
  block: async ({ uri, on }) => {
    await blocklist.set(uri, on);
    if (on && typeOf(uri) === "artist") {
      await query("removeFromLibrary", { libraryItemUris: [uri] }).catch((error) => console.warn("unfollow", error));
    }
    await replay();
  },
});
