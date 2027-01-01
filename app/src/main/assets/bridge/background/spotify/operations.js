export const fetchPlaylist = async (query, uri, offset, limit) => {
  const data = await query("fetchPlaylist", {
    uri,
    offset,
    limit,
    enableWatchFeedEntrypoint: false,
    includeEpisodeContentRatingsV2: false,
  });
  return data.playlistV2;
};
