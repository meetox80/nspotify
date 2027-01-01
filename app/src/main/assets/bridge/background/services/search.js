import { entities } from "../model/entity.js";
import { populated, section } from "../model/sections.js";

const TOP_RESULTS = 4;
const SONGS = 8;

export const createSearch = ({ query, likes }) => ({
  search: async ({ term }) => {
    const data = await query("searchDesktop", {
      searchTerm: term,
      offset: 0,
      limit: 20,
      numberOfTopResults: 5,
      includeAudiobooks: false,
      includeArtistHasConcertsField: false,
      includePreReleases: false,
      includeAlbumPreReleases: false,
      includeAuthors: false,
      includeEpisodeContentRatingsV2: false,
    });
    const found = data.searchV2;
    const within = (key) => entities(found[key]?.items);
    const sections = populated([
      section("Top results", entities(found.topResultsV2?.itemsV2).slice(0, TOP_RESULTS)),
      section("Songs", within("tracksV2").slice(0, SONGS)),
      section("Artists", within("artists")),
      section("Albums", within("albumsV2")),
      section("Playlists", within("playlists")),
      section("Podcasts", within("podcasts")),
    ]);
    await likes.mark(sections.flatMap((entry) => entry.items));
    return { sections };
  },
});
