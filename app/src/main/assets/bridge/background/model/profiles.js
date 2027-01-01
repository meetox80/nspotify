import { entity } from "./entity.js";
import { imageUrl } from "./images.js";

const secure = (url) => (url?.startsWith("https://") ? url : null);

export const profileEntities = (profiles) =>
  (profiles || [])
    .map((profile) => {
      const url = secure(imageUrl(profile.image_url));
      return entity({
        uri: profile.uri,
        name: profile.name,
        images: { items: [{ sources: url ? [{ url }] : [] }] },
      });
    })
    .filter(Boolean);
