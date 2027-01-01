const STORAGE_KEY = "equalizer";

export const createEqualizer = ({ store }) => ({
  equalizer: (settings) => store.set(STORAGE_KEY, settings),
  equalizerState: async () => (await store.get(STORAGE_KEY)) || {},
});
