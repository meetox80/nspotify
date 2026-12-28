(() => {
  const KINDS = { Bell: "peaking", LowShelf: "lowshelf", HighShelf: "highshelf", LowCut: "highpass", HighCut: "lowpass", Notch: "notch" };
  const SLOTS = 24;
  let settings = null;
  let chain = null;
  let rejected = null;

  const configure = () => {
    if (!chain) return;
    const { context, preamp, filters } = chain;
    const on = Boolean(settings && settings.enabled);
    const bands = on ? settings.bands : [];
    preamp.gain.value = on ? settings.headroom : 1;
    filters.forEach((filter, slot) => {
      const band = bands[slot];
      if (!band || !band.on) {
        filter.type = "allpass";
        return;
      }
      filter.type = KINDS[band.kind] || "allpass";
      filter.frequency.value = band.frequency;
      filter.Q.value = band.q;
      filter.gain.value = band.gain;
    });
    if (on && context.state !== "running") context.resume().catch(() => {});
  };

  const attach = (media) => {
    const context = new AudioContext();
    const source = context.createMediaElementSource(media);
    const preamp = context.createGain();
    const filters = Array.from({ length: SLOTS }, () => {
      const filter = context.createBiquadFilter();
      filter.type = "allpass";
      return filter;
    });
    source.connect(preamp);
    let node = preamp;
    for (const filter of filters) {
      node.connect(filter);
      node = filter;
    }
    node.connect(context.destination);
    chain = { media, context, preamp, filters };
    media.addEventListener("play", () => context.resume().catch(() => {}));
    configure();
  };

  const watch = () => {
    if (!settings || !settings.enabled) return;
    const media = document.querySelector("audio");
    if (!media || media === rejected || (chain && chain.media === media)) return;
    try {
      attach(media);
    } catch (error) {
      rejected = media;
      console.warn("nspotify equalizer", error);
    }
  };

  browser.storage.local.get("equalizer").then(({ equalizer }) => {
    settings = equalizer || null;
    watch();
    configure();
  });

  browser.storage.onChanged.addListener((changes, area) => {
    if (area !== "local" || !changes.equalizer) return;
    settings = changes.equalizer.newValue || null;
    watch();
    configure();
  });

  setInterval(watch, 500);
})();
