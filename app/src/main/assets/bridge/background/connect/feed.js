import { currentOf, describeNow, describePlayer, upcomingOf } from "./cluster.js";

const QUEUE_LIMIT = 30;

export const createFeed = ({ emit, details, likes, blocklist, presence, dealer, webDevice }) => {
  let sequence = 0;

  return async (cluster) => {
    const ticket = ++sequence;
    emit("now", describeNow({ cluster, now: Date.now() }));
    if (!presence.watched) {
      if (presence.idle(cluster)) dealer.rest();
      return;
    }
    const state = cluster.player_state || {};
    const current = currentOf(state);
    const upcoming = upcomingOf(state)
      .filter((track) => !blocklist.blocks(track))
      .slice(0, QUEUE_LIMIT);
    const tracks = await details(current ? [current, ...upcoming] : upcoming);
    const track = current ? tracks.shift() : null;
    await likes.mark(track ? [track, ...tracks] : tracks);
    if (ticket !== sequence) return;
    emit("player", describePlayer({ cluster, track, queue: tracks, hereId: webDevice.value, now: Date.now() }));
  };
};
