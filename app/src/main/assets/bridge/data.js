const image = (sources) => {
  if (!sources || !sources.length) return null;
  const sorted = [...sources].sort((a, b) => (a.width || 0) - (b.width || 0));
  return (sorted.find((source) => (source.width || 0) >= 300) || sorted[sorted.length - 1]).url;
};

const largest = (sources) =>
  sources && sources.length ? [...sources].sort((a, b) => (b.width || 0) - (a.width || 0))[0].url : null;

const unwrap = (node) => {
  let current = node;
  for (let depth = 0; current && depth < 6; depth++) {
    if (current.name || current.profile) break;
    const inner = current.itemV2 || current.entity || current.item || current.content || current.track || current.data ||
      (current.releases && current.releases.items && current.releases.items[0]);
    if (!inner || typeof inner !== "object") break;
    current = { _uri: current._uri || current.uri, uid: current.uid, ...inner };
  }
  return current;
};

const artistsOf = (data) => {
  const list = [
    ...((data.artists && data.artists.items) || []),
    ...((data.firstArtist && data.firstArtist.items) || []),
    ...((data.otherArtists && data.otherArtists.items) || []),
  ];
  return list.map((artist) => ({ uri: artist.uri, name: artist.profile ? artist.profile.name : artist.name })).filter((a) => a.name);
};

const plain = (html) => new DOMParser().parseFromString(html, "text/html").body.textContent.trim();

const entity = (node) => {
  const data = unwrap(node);
  if (!data) return null;
  const uri = data.uri || data._uri;
  if (!uri || typeof uri !== "string") return null;
  const parts = uri.split(":");
  let type = parts[1];
  if (type === "user" && parts[3] === "folder") type = "folder";
  else if (type === "user" && parts[3] === "collection") type = "collection";
  if (!["track", "album", "artist", "playlist", "show", "episode", "collection", "folder", "audiobook", "user"].includes(type)) return null;
  const title = data.name || (data.profile && data.profile.name);
  if (!title) return null;
  const album = data.albumOfTrack || data.album;
  const artists = artistsOf(data);
  const cover =
    (data.coverArt && data.coverArt.sources) ||
    (album && album.coverArt && album.coverArt.sources) ||
    (data.images && data.images.items && data.images.items[0] && data.images.items[0].sources) ||
    (data.image && data.image.sources) ||
    (data.visuals && data.visuals.avatarImage && data.visuals.avatarImage.sources) ||
    (data.podcastV2 && data.podcastV2.data && data.podcastV2.data.coverArt && data.podcastV2.data.coverArt.sources);
  const owner = data.ownerV2 && data.ownerV2.data && data.ownerV2.data.name;
  const duration = data.trackDuration || data.duration;
  const names = artists.map((artist) => artist.name).join(", ");
  const kinds = { album: "Album", artist: "Artist", playlist: "Playlist", show: "Podcast", episode: "Episode", folder: "Folder", audiobook: "Audiobook", user: "Profile" };
  let subtitle = names || owner || (data.publisher && data.publisher.name) || kinds[type] || "";
  const mix = type === "playlist" && Boolean(data.format);
  if (mix && data.description) subtitle = plain(data.description) || subtitle;
  if (type === "collection" && data.count !== undefined) subtitle = `${data.count} songs`;
  return {
    type,
    uri,
    uid: data.uid || null,
    title,
    subtitle,
    mix,
    explicit: Boolean(data.contentRating && data.contentRating.label === "EXPLICIT"),
    plays: Number(data.playcount || 0),
    owner: (data.ownerV2 && data.ownerV2.data && data.ownerV2.data.username) || null,
    image: image(cover),
    full: largest(cover),
    duration: duration ? duration.totalMilliseconds : 0,
    albumUri: album ? album.uri || null : null,
    artists,
  };
};

const entities = (list) => (list || []).map(entity).filter(Boolean);
