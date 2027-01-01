import { entities, entity } from "../model/entity.js";

const DISCOGRAPHY_PAGE = 50;

const describeRelease = (release) => {
  const item = entity(release);
  if (item) item.subtitle = [release.date?.year, release.type?.toLowerCase()].filter(Boolean).join(" · ");
  return item;
};

export const createReleases = ({ query }) => ({
  discography: async ({ uri, offset = 0 }) => {
    const data = await query("queryArtistDiscographyAll", {
      uri,
      offset,
      limit: DISCOGRAPHY_PAGE,
      order: "DATE_DESC",
    });
    const found = data.artistUnion.discography.all;
    return {
      items: found.items.map((entry) => describeRelease(entry.releases.items[0])).filter(Boolean),
      total: found.totalCount,
      next: offset + found.items.length,
    };
  },
  releases: async () => {
    const data = await query("queryWhatsNewFeed", {
      offset: 0,
      limit: 50,
      onlyUnPlayedItems: false,
      includedContentTypes: [],
      includeEpisodeContentRatingsV2: false,
    });
    return { items: entities(data.whatsNewFeedItems.items.map((entry) => entry.content?.data)) };
  },
});
