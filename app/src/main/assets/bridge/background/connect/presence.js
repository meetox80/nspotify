import { isPlaying } from "./cluster.js";

export class Presence {
  watched = true;
  sounding = false;

  idle(cluster) {
    return !this.watched && !this.sounding && !isPlaying(cluster);
  }
}
