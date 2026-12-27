const stamp = (iso) =>
  iso ? new Date(iso).toLocaleDateString("en", { day: "numeric", month: "short", year: "numeric" }) : "";

const minutes = (millis) => (millis ? `${Math.max(1, Math.round(millis / 60000))} min` : "");

const episodeItem = (node, showName) => {
  const data = unwrap(node);
  const item = entity(node);
  if (!item || !data) return null;
  const date = stamp(data.releaseDate && data.releaseDate.isoString);
  item.subtitle = [date, minutes(item.duration), showName].filter(Boolean).join(" · ");
  return item;
};

const show = async (uri, offset) => {
  const [meta, list] = await Promise.all([
    query("queryShowMetadataV2", { uri, includeContentCapabilityTrait: false, includeEpisodeContentRatingsV2: false }),
    query("queryPodcastEpisodes", { uri, offset, limit: 50, includeEpisodeContentRatingsV2: false }),
  ]);
  const found = meta.podcastUnionV2;
  const head = entity({ ...found, uri });
  const episodes = list.podcastUnionV2.episodesV2;
  return {
    type: "show",
    title: head.title,
    subtitle: head.subtitle,
    description: found.description || "",
    image: head.image,
    full: head.full,
    context: uri,
    saved: await isSaved(uri),
    tracks: episodes.items.map((item) => episodeItem(item)).filter(Boolean),
    total: episodes.totalCount,
    next: offset + episodes.items.length,
    sections: [],
  };
};

const episode = async (uri) => {
  const data = await query("getEpisodeOrChapter", { uri, includeEpisodeContentRatingsV2: false });
  const found = data.episodeUnionV2;
  const item = episodeItem({ ...found, uri });
  const podcast = found.podcastV2 && found.podcastV2.data;
  return {
    type: "episode",
    title: item.title,
    subtitle: item.subtitle,
    description: found.description || "",
    image: item.image,
    full: item.full,
    context: uri,
    saved: await isSaved(uri),
    tracks: [item],
    total: 1,
    next: 1,
    sections: podcast ? [section("Podcast", entities([podcast]))] : [],
  };
};

const card = (node) => {
  const content = node.content && node.content.data;
  const face = content && ((content.data && content.data.cardRepresentation) || content.cardRepresentation);
  if (!face || !node.uri || !node.uri.startsWith("spotify:page:")) return null;
  return {
    uri: node.uri,
    title: face.title.transformedLabel,
    image: face.artwork ? image(face.artwork.sources) : null,
    color: face.backgroundColor ? face.backgroundColor.hex : null,
  };
};

const categories = async () => {
  const data = await query("browseAll", {
    pagePagination: { offset: 0, limit: 10 },
    sectionPagination: { offset: 0, limit: 99 },
    browseEndUserIntegration: "INTEGRATION_WEB_PLAYER",
  });
  const sections = data.browseStart.sections.items;
  return { cards: sections.flatMap((s) => s.sectionItems.items.map(card)).filter(Boolean) };
};

const titled = (node) => {
  const title = node && node.title;
  return title ? title.transformedLabel || title.translatedBaseText || "" : "";
};

const category = async ({ uri }) => {
  const data = await query("browsePage", {
    uri,
    pagePagination: { offset: 0, limit: 30 },
    sectionPagination: { offset: 0, limit: 20 },
    browseEndUserIntegration: "INTEGRATION_WEB_PLAYER",
    includeEpisodeContentRatingsV2: false,
  });
  const page = data.browse;
  const sections = page.sections.items;
  return {
    title: titled(page.header),
    cards: sections.flatMap((s) => s.sectionItems.items.map(card)).filter(Boolean),
    sections: sections
      .map((s) => section(titled(s.data), entities(s.sectionItems.items)))
      .filter((s) => s.items.length),
  };
};

const discography = async ({ uri, offset = 0 }) => {
  const data = await query("queryArtistDiscographyAll", { uri, offset, limit: 50, order: "DATE_DESC" });
  const found = data.artistUnion.discography.all;
  const items = found.items.map((entry) => {
    const release = entry.releases.items[0];
    const item = entity(release);
    if (item) item.subtitle = [release.date && release.date.year, release.type && release.type.toLowerCase()].filter(Boolean).join(" · ");
    return item;
  });
  return { items: items.filter(Boolean), total: found.totalCount, next: offset + found.items.length };
};

const releases = async () => {
  const data = await query("queryWhatsNewFeed", {
    offset: 0,
    limit: 50,
    onlyUnPlayedItems: false,
    includedContentTypes: [],
    includeEpisodeContentRatingsV2: false,
  });
  const items = data.whatsNewFeedItems.items.map((entry) => entry.content && entry.content.data);
  return { items: entities(items) };
};

const credits = async ({ uri }) => {
  const data = await query("queryTrackCreditsGroupedModal", {
    trackUri: uri,
    contributorsLimit: 100,
    contributorsOffset: 0,
    enableAiDisclosure: false,
  });
  const people = data.trackUnion.creditsTrait.contributors.items || [];
  return { people: people.map(({ uri, name, role }) => ({ uri, name, role })) };
};

const lyrics = async ({ uri }) => {
  try {
    const found = await api(
      `${await spotifyHost()}/color-lyrics/v2/track/${uri.split(":").pop()}?format=json&vocalRemoval=false&market=from_token`,
      undefined,
      "GET",
    );
    const body = found.lyrics;
    return {
      synced: body.syncType === "LINE_SYNCED",
      lines: body.lines.map((line) => ({ time: Number(line.startTimeMs), words: line.words })),
    };
  } catch (error) {
    if (error.status === 404) return { synced: false, lines: [] };
    throw error;
  }
};

const radio = async ({ uri }) => {
  const found = await api(
    `${await spotifyHost()}/inspiredby-mix/v2/seed_to_playlist/${uri}?response-format=json`,
    undefined,
    "GET",
  );
  const mix = found && found.mediaItems && found.mediaItems[0];
  if (!mix) throw new Error("Spotify has no radio for this");
  return { uri: mix.uri };
};

const setQueue = async (change) => {
  const state = cluster && cluster.player_state;
  if (!state) throw new Error("Nothing is playing");
  await command({
    endpoint: "set_queue",
    next_tracks: change([...(state.next_tracks || [])]),
    prev_tracks: state.prev_tracks || [],
    queue_revision: state.queue_revision,
  });
};

const position = (list, uri, uid) => {
  const index = list.findIndex((track) => track.uri === uri && (!uid || track.uid === uid));
  if (index < 0) throw new Error("That song already left the queue");
  return index;
};

Object.assign(methods, {
  categories,
  category,
  discography,
  releases,
  credits,
  lyrics,
  radio,
  unqueue: ({ uri, uid }) =>
    setQueue((list) => {
      list.splice(position(list, uri, uid), 1);
      return list;
    }),
  unqueueMany: ({ items }) =>
    setQueue((list) => {
      items.forEach(({ uri, uid }) => list.splice(position(list, uri, uid), 1));
      return list;
    }),
  playNext: ({ uri, uid }) =>
    setQueue((list) => {
      const [track] = list.splice(position(list, uri, uid), 1);
      return [track, ...list];
    }),
  volume: async ({ device, level }) => {
    const self = await target();
    await api(
      `${spclient}/connect-state/v1/connect/volume/from/${self}/to/${device}`,
      { volume: Math.round(level * 65535) },
      "PUT",
    );
  },
});
