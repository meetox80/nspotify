import { entities } from "../model/entity.js";
import { imageUrl } from "../model/images.js";
import { typeOf } from "../model/uri.js";
import { LruCache } from "../util/lru.js";

const CACHE_LIMIT = 500;
const TRACK_PREFIX = "spotify:track:";

const describe = (track, found) => {
  const meta = track.metadata || {};
  return {
    type: typeOf(track.uri),
    uri: track.uri,
    uid: track.uid || null,
    title: found?.title || meta.title || "",
    subtitle: found?.subtitle || meta.artist_name || meta.album_title || "",
    image: found?.image || imageUrl(meta.image_large_url || meta.image_url),
    duration: found?.duration || Number(meta.duration || 0),
    albumUri: found?.albumUri || meta.album_uri || null,
    explicit: Boolean(found?.explicit || meta.is_explicit === "true"),
    artists: found?.artists || [],
  };
};

export const createDetails = ({ query }) => {
  const known = new LruCache(CACHE_LIMIT);

  const learn = async (tracks) => {
    const missing = [...new Set(tracks.map((track) => track.uri))].filter(
      (uri) => uri.startsWith(TRACK_PREFIX) && !known.has(uri),
    );
    if (!missing.length) return;
    const data = await query("decorateContextTracks", { uris: missing });
    for (const found of entities(data.tracks)) known.set(found.uri, found);
  };

  return async (tracks) => {
    await learn(tracks);
    return tracks.map((track) => describe(track, known.get(track.uri)));
  };
};
