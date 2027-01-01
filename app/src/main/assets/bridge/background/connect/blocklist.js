import { typeOf } from "../model/uri.js";
import { BridgeError } from "../util/errors.js";
import { isPlaying, upcomingOf } from "./cluster.js";

const SETS = new Map([
  ["artist", "artistban"],
  ["track", "ban"],
]);

export class Blocklist {
  #collection;
  #commands;
  #webDevice;
  #emit;
  #uris = new Set();
  #handled = null;

  constructor({ collection, commands, webDevice, emit }) {
    this.#collection = collection;
    this.#commands = commands;
    this.#webDevice = webDevice;
    this.#emit = emit;
  }

  blocks(track) {
    return this.#uris.has(track.uri) || Boolean(track.metadata && this.#uris.has(track.metadata.artist_uri));
  }

  async load() {
    const found = new Set();
    for (const set of SETS.values()) {
      let token;
      do {
        const page = await this.#collection("paging", { set, pagination_token: token });
        for (const item of page.items || []) found.add(item.uri);
        token = page.next_page_token;
      } while (token);
    }
    this.#uris = found;
    this.#publish();
  }

  async set(uri, on) {
    const set = SETS.get(typeOf(uri));
    if (!set) throw new BridgeError("Only songs and artists can be blocked");
    await this.#collection("write", { set, items: [on ? { uri } : { uri, is_removed: true }] });
    if (on) this.#uris.add(uri);
    else this.#uris.delete(uri);
    this.#publish();
  }

  async enforce(cluster) {
    const state = cluster.player_state || {};
    if (!state.track || !isPlaying(cluster) || cluster.active_device_id !== this.#webDevice.value) return;
    if (!this.blocks(state.track) || this.#handled === state.playback_id) return;
    this.#handled = state.playback_id;
    const allowed = upcomingOf(state).find((track) => !this.blocks(track));
    const body = allowed
      ? { endpoint: "skip_next", track: { uri: allowed.uri, uid: allowed.uid || "" } }
      : { endpoint: "pause" };
    try {
      await this.#commands.send(body);
    } catch (error) {
      this.#handled = null;
      console.warn("blocked", error);
    }
  }

  #publish() {
    this.#emit("blocked", { uris: [...this.#uris] });
  }
}
