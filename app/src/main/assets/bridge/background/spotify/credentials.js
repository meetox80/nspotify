import { Cell } from "../util/cell.js";

const REPLAYED_HEADERS = ["authorization", "client-token", "spotify-app-version", "app-platform"];
const OBSERVED_HEADERS = new Set([...REPLAYED_HEADERS, "user-agent"]);
const BEARER_PREFIX = "Bearer ";

export class Credentials {
  #observed = {};
  #bearer = new Cell();

  get bearer() {
    return this.#bearer.value;
  }

  get accessToken() {
    return this.bearer?.slice(BEARER_PREFIX.length) ?? null;
  }

  get userAgent() {
    return this.#observed["user-agent"] || navigator.userAgent;
  }

  ready(timeout, failure) {
    return this.#bearer.ready(timeout, failure);
  }

  headers() {
    const replayed = {};
    for (const name of REPLAYED_HEADERS) {
      const value = name === "authorization" ? this.bearer : this.#observed[name];
      if (value) replayed[name] = value;
    }
    return replayed;
  }

  observe(requestHeaders) {
    const found = {};
    for (const { name, value } of requestHeaders) {
      const key = name.toLowerCase();
      if (OBSERVED_HEADERS.has(key)) found[key] = value;
    }
    const { authorization, ...others } = found;
    if (!authorization?.startsWith(BEARER_PREFIX)) return false;
    Object.assign(this.#observed, others);
    const fresh = this.bearer !== authorization;
    this.#bearer.set(authorization);
    return fresh;
  }

  revoke() {
    this.#bearer.clear();
  }
}
