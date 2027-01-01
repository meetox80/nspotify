import { mapInBatches } from "../util/batches.js";
import { BridgeError, HttpError } from "../util/errors.js";
import { extractHashes, locateChunks } from "./hashes.js";

const STORAGE_KEY = "hashes";
const WEB_PLAYER_TIMEOUT = 20_000;
const NOT_READY = "Spotify isn't ready yet";
const FETCH_BATCH = 8;
const LIKELY_CHUNKS = /xpui-routes-(search|album|artist|playlist|your-library|profile)/;

const directoryOf = (url) => url.slice(0, url.lastIndexOf("/") + 1);

export class HashCatalog {
  #webPlayer;
  #store;
  #fetch;
  #script = null;
  #hashes = {};
  #missing = new Set();
  #loading = null;

  constructor({ webPlayer, store, fetch = globalThis.fetch }) {
    this.#webPlayer = webPlayer;
    this.#store = store;
    this.#fetch = (url, init) => fetch(url, init);
  }

  async find(operation) {
    while (this.#loading) await this.#loading.catch(() => {});
    if (this.#script !== this.#webPlayer.value || !this.#known(operation)) {
      this.#loading = this.#load(operation).finally(() => {
        this.#loading = null;
      });
      await this.#loading;
    }
    const hash = this.#hashes[operation];
    if (!hash) throw new BridgeError(`Spotify no longer offers ${operation}`);
    return hash;
  }

  #known(operation) {
    return Boolean(this.#hashes[operation]) || this.#missing.has(operation);
  }

  async #load(operation) {
    const script = await this.#webPlayer.ready(WEB_PLAYER_TIMEOUT, NOT_READY);
    if (this.#script !== script) await this.#switchTo(script);
    if (this.#known(operation)) return;
    await this.#scan(script, operation);
    if (!this.#hashes[operation]) this.#missing.add(operation);
    await this.#store.set(STORAGE_KEY, { script, values: this.#hashes });
  }

  async #switchTo(script) {
    const stored = await this.#store.get(STORAGE_KEY);
    this.#hashes = stored?.script === script ? stored.values : {};
    this.#missing = new Set();
    this.#script = script;
  }

  async #scan(script, operation) {
    const main = await this.#text(script);
    this.#absorb(main);
    if (this.#hashes[operation]) return;
    const chunks = locateChunks(main, directoryOf(script));
    const likely = chunks.filter((chunk) => LIKELY_CHUNKS.test(chunk.name));
    const others = chunks.filter((chunk) => !LIKELY_CHUNKS.test(chunk.name));
    for (const group of [likely, others]) {
      await mapInBatches(group, FETCH_BATCH, (chunk) => this.#absorbChunk(chunk));
      if (this.#hashes[operation]) return;
    }
  }

  async #absorbChunk({ url }) {
    const response = await this.#fetch(url);
    if (response.ok) this.#absorb(await response.text());
  }

  async #text(url) {
    const response = await this.#fetch(url);
    if (!response.ok) throw new HttpError(response.status);
    return response.text();
  }

  #absorb(source) {
    for (const [operation, hash] of extractHashes(source)) this.#hashes[operation] = hash;
  }
}
