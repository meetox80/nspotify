import { entities, entity, headOf, unwrap } from "../../model/entity.js";
import { section } from "../../model/sections.js";
import { BridgeError } from "../../util/errors.js";

const PAGE_SIZE = 50;

const formatDate = (iso) =>
  iso ? new Date(iso).toLocaleDateString("en", { day: "numeric", month: "short", year: "numeric" }) : "";

const formatMinutes = (millis) => (millis ? `${Math.max(1, Math.round(millis / 60_000))} min` : "");

const episodeOf = (node, showName) => {
  const data = unwrap(node);
  const item = entity(node);
  if (!item || !data) return null;
  item.subtitle = [formatDate(data.releaseDate?.isoString), formatMinutes(item.duration), showName]
    .filter(Boolean)
    .join(" · ");
  return item;
};

const requireEpisode = (node) => {
  const item = episodeOf(node);
  if (!item) throw new BridgeError("Spotify returned an incomplete page");
  return item;
};

export const createShowPage =
  ({ query, saved }) =>
  async (uri, offset) => {
    const [meta, list, isSaved] = await Promise.all([
      query("queryShowMetadataV2", { uri, includeContentCapabilityTrait: false, includeEpisodeContentRatingsV2: false }),
      query("queryPodcastEpisodes", { uri, offset, limit: PAGE_SIZE, includeEpisodeContentRatingsV2: false }),
      saved.isSaved(uri),
    ]);
    const found = meta.podcastUnionV2;
    const head = headOf(found, uri);
    const episodes = list.podcastUnionV2.episodesV2;
    return {
      type: "show",
      title: head.title,
      subtitle: head.subtitle,
      description: found.description || "",
      image: head.image,
      full: head.full,
      context: uri,
      saved: isSaved,
      tracks: episodes.items.map((item) => episodeOf(item)).filter(Boolean),
      total: episodes.totalCount,
      next: offset + episodes.items.length,
      sections: [],
    };
  };

export const createEpisodePage =
  ({ query, saved }) =>
  async (uri) => {
    const [data, isSaved] = await Promise.all([
      query("getEpisodeOrChapter", { uri, includeEpisodeContentRatingsV2: false }),
      saved.isSaved(uri),
    ]);
    const found = data.episodeUnionV2;
    const item = requireEpisode({ ...found, uri });
    const podcast = found.podcastV2?.data;
    return {
      type: "episode",
      title: item.title,
      subtitle: item.subtitle,
      description: found.description || "",
      image: item.image,
      full: item.full,
      context: uri,
      saved: isSaved,
      tracks: [item],
      total: 1,
      next: 1,
      sections: podcast ? [section("Podcast", entities([podcast]))] : [],
    };
  };
