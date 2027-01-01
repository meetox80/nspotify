import { entities, entity } from "../../model/entity.js";
import { imageUrl, largestImage } from "../../model/images.js";
import { profileEntities } from "../../model/profiles.js";
import { populated, section } from "../../model/sections.js";
import { userOf } from "../../model/uri.js";
import { mapInBatches } from "../../util/batches.js";
import { fetchPlaylist } from "../../spotify/operations.js";

const COVER_BATCH = 8;
const NO_TOP_CONTENT = { artists: [], tracks: [] };

export const createPersonPage = ({ query, client, spclient, likes, account }) => {
  const topContent = async () => {
    const input = { offset: 0, limit: 10, sortBy: "AFFINITY", timeRange: "SHORT_TERM" };
    try {
      const data = await query("userTopContent", {
        includeTopArtists: true,
        topArtistsInput: input,
        includeTopTracks: true,
        topTracksInput: input,
      });
      const found = data.me.profile;
      return {
        artists: entities(found.topArtists?.items),
        tracks: await likes.mark(entities(found.topTracks?.items)),
      };
    } catch (error) {
      console.warn("top content", error);
      return NO_TOP_CONTENT;
    }
  };

  const avatarOf = async () => {
    const { avatar } = (await query("profileAttributes", {})).me.profile;
    return largestImage(avatar?.sources);
  };

  const coverOf = async (uri) => {
    const found = await fetchPlaylist(query, uri, 0, 1);
    return entity({ ...found, uri })?.image ?? null;
  };

  const withCover = async (item) => {
    if (item.image) return item;
    try {
      return { ...item, image: await coverOf(item.uri) };
    } catch (error) {
      console.warn("cover", error);
      return item;
    }
  };

  return async (uri) => {
    const name = userOf(uri);
    const [found, username] = await Promise.all([
      client.get(
        `${await spclient()}/user-profile-view/v3/profile/${encodeURIComponent(name)}?playlist_limit=50&artist_limit=10&episode_limit=10&market=from_token`,
      ),
      account.username(),
    ]);
    const own = decodeURIComponent(name) === username;
    const face = imageUrl(found.image_url);
    const [top, avatar, playlists] = await Promise.all([
      own ? topContent() : NO_TOP_CONTENT,
      own ? avatarOf() : null,
      mapInBatches(profileEntities(found.public_playlists), COVER_BATCH, withCover),
    ]);
    const image = avatar || face;
    return {
      type: "user",
      title: found.name || name,
      subtitle: "",
      followers: found.followers_count || 0,
      following: found.following_count || 0,
      image,
      full: image,
      context: uri,
      tracks: top.tracks,
      total: top.tracks.length,
      next: top.tracks.length,
      sections: populated([
        section("Top artists this month", top.artists),
        section(
          "Public playlists",
          playlists.map((item) => ({ ...item, owned: own })),
        ),
        section("Recently played artists", profileEntities(found.recently_played_artists)),
      ]),
    };
  };
};
