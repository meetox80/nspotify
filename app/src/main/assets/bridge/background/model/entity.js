import { BridgeError } from "../util/errors.js";
import { largestImage, pickImage } from "./images.js";
import { plainText } from "./text.js";
import { kindOf } from "./uri.js";

const ENTITY_TYPES = new Set([
  "track",
  "album",
  "artist",
  "playlist",
  "show",
  "episode",
  "collection",
  "folder",
  "audiobook",
  "user",
]);

const KIND_LABELS = {
  album: "Album",
  artist: "Artist",
  playlist: "Playlist",
  show: "Podcast",
  episode: "Episode",
  folder: "Folder",
  audiobook: "Audiobook",
  user: "Profile",
};

const MAX_UNWRAP_DEPTH = 6;

const innerOf = (node) =>
  node.itemV2 ||
  node.entity ||
  node.item ||
  node.content ||
  node.track ||
  node.data ||
  node.releases?.items?.[0];

export const unwrap = (node) => {
  let current = node;
  for (let depth = 0; current && depth < MAX_UNWRAP_DEPTH; depth++) {
    if (current.name || current.profile) break;
    const inner = innerOf(current);
    if (!inner || typeof inner !== "object") break;
    current = { _uri: current._uri || current.uri, uid: current.uid, ...inner };
  }
  return current;
};

const artistsOf = (data) =>
  [data.artists, data.firstArtist, data.otherArtists]
    .flatMap((group) => group?.items ?? [])
    .map((artist) => ({ uri: artist.uri, name: artist.profile ? artist.profile.name : artist.name }))
    .filter((artist) => artist.name);

const coverSourcesOf = (data, album) =>
  data.coverArt?.sources ||
  album?.coverArt?.sources ||
  data.images?.items?.[0]?.sources ||
  data.image?.sources ||
  data.visuals?.avatarImage?.sources ||
  data.podcastV2?.data?.coverArt?.sources;

const bylineOf = (data, type, artists) =>
  artists.map((artist) => artist.name).join(", ") ||
  data.ownerV2?.data?.name ||
  data.publisher?.name ||
  KIND_LABELS[type] ||
  "";

const subtitleOf = (data, type, artists, mix) => {
  if (type === "collection" && data.count !== undefined) return `${data.count} songs`;
  const byline = bylineOf(data, type, artists);
  return mix && data.description ? plainText(data.description) || byline : byline;
};

export const entity = (node) => {
  const data = unwrap(node);
  if (!data) return null;
  const uri = data.uri || data._uri;
  if (!uri || typeof uri !== "string") return null;
  const type = kindOf(uri);
  if (!ENTITY_TYPES.has(type)) return null;
  const title = data.name || data.profile?.name;
  if (!title) return null;
  const album = data.albumOfTrack || data.album;
  const artists = artistsOf(data);
  const cover = coverSourcesOf(data, album);
  const mix = type === "playlist" && Boolean(data.format);
  const duration = data.trackDuration || data.duration;
  return {
    type,
    uri,
    uid: data.uid || null,
    title,
    subtitle: subtitleOf(data, type, artists, mix),
    mix,
    explicit: data.contentRating?.label === "EXPLICIT",
    plays: Number(data.playcount || 0),
    owner: data.ownerV2?.data?.username || null,
    image: pickImage(cover),
    full: largestImage(cover),
    duration: duration ? duration.totalMilliseconds : 0,
    albumUri: album ? album.uri || null : null,
    artists,
  };
};

export const entities = (list) => (list || []).map((node) => entity(node)).filter(Boolean);

export const headOf = (found, uri) => {
  const head = entity({ ...found, uri });
  if (!head) throw new BridgeError("Spotify returned an incomplete page");
  return head;
};
