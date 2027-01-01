import { typeOf } from "../model/uri.js";
import { isGone } from "../util/errors.js";
import { toDeviceVolume } from "./cluster.js";

const READY_TIMEOUT = 15_000;
const NOT_READY = "The player isn't ready yet";
const DEFAULT_ORIGIN = "harmony";
const ORIGINS = new Set(["album", "playlist", "artist", "show", "episode"]);

const playOrigin = (context) => {
  const type = typeOf(context);
  return { feature_identifier: ORIGINS.has(type) ? type : DEFAULT_ORIGIN, view_uri: context };
};

const playOptions = ({ track, uid, shuffle }) => {
  const options = {};
  if (track) options.skip_to = uid ? { track_uri: track, track_uid: uid } : { track_uri: track };
  if (shuffle !== null) options.player_options_override = { shuffling_context: shuffle };
  return options;
};

export const createCommands = ({ client, endpoints, dealer, webDevice, emit }) => {
  const target = () => webDevice.ready(READY_TIMEOUT, NOT_READY);

  const connectState = async (path) => `${await endpoints.spclient()}/connect-state/v1/${path}`;

  const activeDevice = (fallback) => {
    const cluster = dealer.cluster;
    const active = cluster?.active_device_id;
    return active && cluster.devices?.[active] ? active : fallback;
  };

  const deliver = async (from, to, body) =>
    client.post(await connectState(`player/command/from/${from}/to/${to}`), { command: body });

  const send = async (body) => {
    const from = await target();
    const to = activeDevice(from);
    const routes = to === from ? [[from, from]] : [[from, to], [from, from]];
    for (const [source, destination] of routes) {
      try {
        return await deliver(source, destination, body);
      } catch (error) {
        if (!isGone(error)) throw error;
      }
    }
    webDevice.clear();
    emit("expired");
    const renewed = await target();
    return deliver(renewed, renewed, body);
  };

  const transfer = async ({ device, paused = "restore" }) => {
    const self = await target();
    const from = dealer.cluster?.active_device_id || self;
    await client.post(await connectState(`connect/transfer/from/${from}/to/${device || self}`), {
      transfer_options: { restore_paused: paused },
    });
  };

  const play = ({ context, track = null, uid = null, shuffle = null }) =>
    send({
      endpoint: "play",
      context: { uri: context, url: `context://${context}` },
      play_origin: playOrigin(context),
      options: playOptions({ track, uid, shuffle }),
    });

  const setVolume = async ({ device, level }) => {
    const self = await target();
    await client.put(await connectState(`connect/volume/from/${self}/to/${device}`), {
      volume: toDeviceVolume(level),
    });
  };

  return { send, transfer, play, setVolume };
};
