(() => {
  const STORAGE_KEY = "equalizer";
  const BAND_SLOTS = 24;
  const FILTER_TYPES = {
    Bell: "peaking",
    LowShelf: "lowshelf",
    HighShelf: "highshelf",
    LowCut: "highpass",
    HighCut: "lowpass",
    Notch: "notch",
  };

  let settings = null;
  let chain = null;
  let rejected = null;

  const ignoreFailure = () => {};

  const wire = (nodes) => nodes.reduce((from, to) => from.connect(to));

  const createFilter = (context) => {
    const filter = context.createBiquadFilter();
    filter.type = "allpass";
    return filter;
  };

  const buildChain = (media) => {
    const context = new AudioContext();
    try {
      const source = context.createMediaElementSource(media);
      const preamp = context.createGain();
      const filters = Array.from({ length: BAND_SLOTS }, () => createFilter(context));
      wire([source, preamp, ...filters, context.destination]);
      media.addEventListener("play", () => context.resume().catch(ignoreFailure));
      return { media, context, preamp, filters };
    } catch (error) {
      context.close().catch(ignoreFailure);
      throw error;
    }
  };

  const tune = (filter, band) => {
    if (!band?.on) {
      filter.type = "allpass";
      return;
    }
    filter.type = FILTER_TYPES[band.kind] || "allpass";
    filter.frequency.value = band.frequency;
    filter.Q.value = band.q;
    filter.gain.value = band.gain;
  };

  const configure = () => {
    if (!chain) return;
    const enabled = Boolean(settings?.enabled);
    chain.preamp.gain.value = enabled ? (settings.headroom ?? 1) : 1;
    chain.filters.forEach((filter, slot) => tune(filter, enabled ? settings.bands?.[slot] : null));
    if (enabled && chain.context.state !== "running") chain.context.resume().catch(ignoreFailure);
  };

  const attach = (media) => {
    const previous = chain;
    chain = buildChain(media);
    previous?.context.close().catch(ignoreFailure);
    configure();
  };

  const watch = () => {
    if (!settings?.enabled) return;
    const media = document.querySelector("audio");
    if (!media || media === rejected || media === chain?.media) return;
    try {
      attach(media);
    } catch (error) {
      rejected = media;
      console.warn("nspotify equalizer", error);
    }
  };

  const update = (next) => {
    settings = next || null;
    watch();
    configure();
  };

  browser.storage.local.get(STORAGE_KEY).then((stored) => update(stored[STORAGE_KEY]));
  browser.storage.onChanged.addListener((changes, area) => {
    if (area === "local" && changes[STORAGE_KEY]) update(changes[STORAGE_KEY].newValue);
  });
  new MutationObserver(watch).observe(document.documentElement, { childList: true, subtree: true });
})();
