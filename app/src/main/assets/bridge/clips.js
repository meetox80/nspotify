(() => {
  const seen = new WeakSet();
  const quieted = new WeakSet();
  const play = HTMLMediaElement.prototype.play;

  const quiet = (media) => {
    if (media.muted || media.currentSrc.startsWith("blob:") || !(media.duration < 1.5)) return;
    quieted.add(media);
    media.muted = true;
  };

  const restore = (media) => {
    if (quieted.delete(media)) media.muted = false;
  };

  HTMLMediaElement.prototype.play = function () {
    if (!seen.has(this)) {
      seen.add(this);
      this.addEventListener("loadedmetadata", () => quiet(this));
      this.addEventListener("ended", () => restore(this));
      this.addEventListener("emptied", () => restore(this));
    }
    if (this.readyState > 0) quiet(this);
    return play.apply(this, arguments);
  };
})();
