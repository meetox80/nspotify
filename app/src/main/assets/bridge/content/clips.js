(() => {
  const CLIP_SECONDS = 1.5;
  const watched = new WeakSet();
  const silenced = new WeakSet();
  const play = HTMLMediaElement.prototype.play;

  const isClip = (media) =>
    !media.muted && !media.currentSrc.startsWith("blob:") && media.duration < CLIP_SECONDS;

  const silence = (media) => {
    if (!isClip(media)) return;
    silenced.add(media);
    media.muted = true;
  };

  const restore = (media) => {
    if (silenced.delete(media)) media.muted = false;
  };

  const watch = (media) => {
    if (watched.has(media)) return;
    watched.add(media);
    media.addEventListener("loadedmetadata", () => silence(media));
    media.addEventListener("ended", () => restore(media));
    media.addEventListener("emptied", () => restore(media));
  };

  HTMLMediaElement.prototype.play = function (...args) {
    watch(this);
    if (this.readyState > 0) silence(this);
    return play.apply(this, args);
  };
})();
