import { routeOf } from "../../model/uri.js";
import { BridgeError } from "../../util/errors.js";
import { createAlbumPage } from "./album.js";
import { createArtistPage } from "./artist.js";
import { createCollectionPage } from "./collection.js";
import { createPersonPage } from "./person.js";
import { createEpisodePage, createShowPage } from "./podcast.js";
import { createPlaylistPage } from "./playlist.js";

export const createPages = (dependencies) => {
  const pages = new Map([
    ["collection", createCollectionPage(dependencies)],
    ["playlist", createPlaylistPage(dependencies)],
    ["album", createAlbumPage(dependencies)],
    ["artist", createArtistPage(dependencies)],
    ["show", createShowPage(dependencies)],
    ["user", createPersonPage(dependencies)],
    ["episode", createEpisodePage(dependencies)],
  ]);

  return {
    open: async ({ uri, offset = 0 }) => {
      const page = pages.get(routeOf(uri));
      if (!page) throw new BridgeError("This can't be opened yet");
      return page(uri, offset);
    },
  };
};
