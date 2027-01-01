export const createPlayback = ({ commands }) => {
  const control = (endpoint, fields) => commands.send({ endpoint, ...fields });

  return {
    play: commands.play,
    pause: () => control("pause"),
    resume: () => control("resume"),
    next: () => control("skip_next"),
    previous: () => control("skip_prev"),
    skipTo: ({ uri, uid }) => control("skip_next", { track: { uri, uid: uid || "" } }),
    seek: ({ position }) => control("seek_to", { value: Math.round(position) }),
    shuffle: ({ on }) => control("set_shuffling_context", { value: on }),
    repeat: async ({ mode }) => {
      await control("set_repeating_context", { value: mode !== "off" });
      await control("set_repeating_track", { value: mode === "track" });
    },
    transfer: commands.transfer,
    playHere: () => commands.transfer({ paused: "resume" }),
    volume: commands.setVolume,
  };
};
