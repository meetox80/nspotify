import { BridgeError } from "../util/errors.js";

const ENDPOINT = "https://api-partner.spotify.com/pathfinder/v2/query";

export const createPathfinder =
  ({ client, hashes }) =>
  async (operationName, variables) => {
    const sha256Hash = await hashes.find(operationName);
    const result = await client.post(ENDPOINT, {
      variables,
      operationName,
      extensions: { persistedQuery: { version: 1, sha256Hash } },
    });
    if (!result?.data) throw new BridgeError(result?.errors?.[0]?.message || "Empty answer from Spotify");
    return result.data;
  };
