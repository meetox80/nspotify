import { chunk } from "../util/batches.js";

const BATCH_SIZE = 50;

export const createLikes = ({ query }) => {
  const state = async (uris) => {
    const data = await query("areEntitiesInLibrary", { uris });
    return data.lookup.flat().map((entry) => Boolean(entry?.data?.saved));
  };

  const mark = async (items) => {
    for (const batch of chunk(
      items.filter((item) => item.type === "track"),
      BATCH_SIZE,
    )) {
      try {
        const saved = await state(batch.map((item) => item.uri));
        batch.forEach((item, position) => {
          item.liked = saved[position];
        });
      } catch (error) {
        console.warn("liked state", error);
      }
    }
    return items;
  };

  return { state, mark };
};
