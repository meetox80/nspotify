import { pickImage } from "../model/images.js";
import { profileEntities } from "../model/profiles.js";
import { userOf } from "../model/uri.js";
import { BridgeError } from "../util/errors.js";

const CONNECTION_KINDS = new Set(["followers", "following"]);

export const createProfile = ({ query, client, spclient }) => ({
  profile: async () => {
    const found = (await query("profileAttributes", {})).me.profile;
    return {
      name: found.name || found.username,
      image: pickImage(found.avatar?.sources),
      uri: `spotify:user:${found.username}`,
    };
  },
  connections: async ({ uri, kind }) => {
    if (!CONNECTION_KINDS.has(kind)) throw new BridgeError(`Unknown connection kind ${kind}`);
    const found = await client.get(
      `${await spclient()}/user-profile-view/v3/profile/${encodeURIComponent(userOf(uri))}/${kind}?market=from_token`,
    );
    return { items: profileEntities(found?.profiles) };
  },
});
