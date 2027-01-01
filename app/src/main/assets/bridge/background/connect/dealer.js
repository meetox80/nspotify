import { fromBase64, randomHex, readJson } from "../util/bytes.js";
import { Emitter } from "../util/emitter.js";

const PING_INTERVAL = 30_000;
const PING_MESSAGE = '{"type":"ping"}';
const RETRY_BASE = 2_000;
const RETRY_CAP = 60_000;
const OBSERVER_BYTES = 20;
const CONNECTION_HEADER = "Spotify-Connection-Id";
const CLUSTER_TOPIC = "hm://connect-state/v1/cluster";

const REGISTRATION = {
  member_type: "CONNECT_STATE",
  device: { device_info: { capabilities: { can_be_player: false, hidden: true, needs_full_player_state: true } } },
};

export const retryDelay = (failures) => Math.min(RETRY_CAP, RETRY_BASE * 2 ** failures);

const decodePayload = (message) => {
  const [payload] = message.payloads ?? [];
  return typeof payload === "string" ? readJson([fromBase64(payload)]) : payload;
};

export class Dealer extends Emitter {
  #credentials;
  #endpoints;
  #client;
  #session;
  #presence;
  #openSocket;
  #socket = null;
  #connecting = false;
  #connectionId = null;
  #observerId = null;
  #cluster = null;
  #pinger = null;
  #retry = null;
  #failures = 0;
  #epoch = 0;

  constructor({ credentials, endpoints, client, session, presence, openSocket = (url) => new WebSocket(url) }) {
    super();
    this.#credentials = credentials;
    this.#endpoints = endpoints;
    this.#client = client;
    this.#session = session;
    this.#presence = presence;
    this.#openSocket = openSocket;
  }

  get cluster() {
    return this.#cluster;
  }

  get connected() {
    return this.#socket !== null;
  }

  resetBackoff() {
    this.#failures = 0;
  }

  async connect() {
    if (this.#socket || this.#connecting || this.#presence.idle(this.#cluster) || !this.#credentials.bearer) return;
    this.#connecting = true;
    const epoch = this.#epoch;
    try {
      if (!(await this.#session.isSignedIn())) return;
      const { dealer } = await this.#endpoints.refresh();
      const token = this.#credentials.accessToken;
      if (epoch === this.#epoch && token) this.#open(dealer, token);
    } catch (error) {
      console.warn("dealer", error);
      if (epoch === this.#epoch) this.#retryLater();
    } finally {
      this.#connecting = false;
    }
  }

  rest() {
    clearInterval(this.#pinger);
    clearTimeout(this.#retry);
    const socket = this.#socket;
    this.#socket = null;
    this.#connectionId = null;
    this.#epoch++;
    if (!socket) return;
    socket.onclose = null;
    socket.onmessage = null;
    socket.close();
  }

  close() {
    this.rest();
    this.#cluster = null;
  }

  async replay() {
    if (!this.#cluster) return;
    try {
      await this.emit("cluster", this.#cluster);
    } catch (error) {
      console.warn("player state", error);
    }
  }

  #open(host, token) {
    this.#observerId ??= randomHex(OBSERVER_BYTES);
    const socket = this.#openSocket(`wss://${host}/?access_token=${encodeURIComponent(token)}`);
    socket.onclose = () => {
      if (this.#socket === socket) this.#retryLater();
    };
    socket.onmessage = (event) => this.#receive(event.data);
    this.#socket = socket;
    this.#pinger = setInterval(() => {
      if (socket.readyState === WebSocket.OPEN) socket.send(PING_MESSAGE);
    }, PING_INTERVAL);
    this.#announce("open");
  }

  #retryLater() {
    this.rest();
    this.#failures++;
    this.#retry = setTimeout(() => this.connect(), retryDelay(this.#failures));
  }

  #announce(type, payload) {
    this.emit(type, payload).catch((error) => console.warn("dealer", type, error));
  }

  async #receive(data) {
    try {
      const message = JSON.parse(data);
      const connectionId = message.headers?.[CONNECTION_HEADER];
      if (connectionId) {
        this.#connectionId = connectionId;
        await this.#register();
        this.#failures = 0;
      } else if (message.uri?.startsWith(CLUSTER_TOPIC)) {
        const update = await decodePayload(message);
        if (update?.cluster) await this.#publish(update.cluster);
      }
    } catch (error) {
      console.warn("player state", error);
    }
  }

  async #register() {
    const host = await this.#endpoints.spclient();
    const state = await this.#client.put(`${host}/connect-state/v1/devices/hobs_${this.#observerId}`, REGISTRATION, {
      "x-spotify-connection-id": this.#connectionId,
    });
    if (state) await this.#publish(state);
  }

  async #publish(cluster) {
    this.#cluster = cluster;
    await this.emit("cluster", cluster);
  }
}
