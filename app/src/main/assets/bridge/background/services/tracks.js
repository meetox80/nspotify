import { idOf } from "../model/uri.js";
import { BridgeError } from "../util/errors.js";

export const createTracks = ({ query, client, spclient }) => ({
  credits: async ({ uri }) => {
    const data = await query("queryTrackCreditsGroupedModal", {
      trackUri: uri,
      contributorsLimit: 100,
      contributorsOffset: 0,
      enableAiDisclosure: false,
    });
    const people = data.trackUnion.creditsTrait.contributors.items || [];
    return { people: people.map(({ uri: person, name, role }) => ({ uri: person, name, role })) };
  },
  lyrics: async ({ uri }) => {
    try {
      const found = await client.get(
        `${await spclient()}/color-lyrics/v2/track/${idOf(uri)}?format=json&vocalRemoval=false&market=from_token`,
      );
      return {
        synced: found.lyrics.syncType === "LINE_SYNCED",
        lines: found.lyrics.lines.map((line) => ({ time: Number(line.startTimeMs), words: line.words })),
      };
    } catch (error) {
      if (error.status === 404) return { synced: false, lines: [] };
      throw error;
    }
  },
  radio: async ({ uri }) => {
    const found = await client.get(`${await spclient()}/inspiredby-mix/v2/seed_to_playlist/${uri}?response-format=json`);
    const mix = found?.mediaItems?.[0];
    if (!mix) throw new BridgeError("Spotify has no radio for this");
    return { uri: mix.uri };
  },
});
