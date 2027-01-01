import { isPlayable } from "../model/uri.js";

const VOLUME_SCALE = 65_535;

export const isPlaying = (cluster) => Boolean(cluster?.player_state?.is_playing && !cluster.player_state.is_paused);

export const upcomingOf = (state) => (state.next_tracks || []).filter((track) => isPlayable(track.uri));

export const currentOf = (state) => (state.track?.uri?.startsWith("spotify:") ? state.track : null);

export const toDeviceVolume = (fraction) => Math.round(fraction * VOLUME_SCALE);

const repeatModeOf = (options) => {
  if (options.repeating_track) return "track";
  return options.repeating_context ? "context" : "off";
};

const describeDevices = (cluster, hereId) =>
  Object.entries(cluster.devices || {})
    .filter(([, device]) => !device.capabilities?.hidden)
    .map(([id, device]) => ({
      id,
      name: device.name,
      kind: String(device.device_type || "").toLowerCase(),
      active: id === cluster.active_device_id,
      here: id === hereId,
      volume: Number(device.volume || 0) / VOLUME_SCALE,
      adjustable: !device.capabilities?.disable_volume,
    }));

const positionOf = (state, playing, now) => {
  const elapsed = playing ? Math.max(0, now - Number(state.timestamp || now)) : 0;
  return Number(state.position_as_of_timestamp || 0) + elapsed;
};

export const describeNow = ({ cluster, now }) => {
  const state = cluster.player_state || {};
  const playing = isPlaying(cluster);
  return {
    uri: currentOf(state)?.uri ?? null,
    playing,
    position: positionOf(state, playing, now),
    duration: Number(state.duration || 0),
  };
};

export const describePlayer = ({ cluster, track, queue, hereId, now }) => {
  const state = cluster.player_state || {};
  const options = state.options || {};
  const playing = isPlaying(cluster);
  const active = cluster.active_device_id && cluster.devices?.[cluster.active_device_id];
  return {
    devices: describeDevices(cluster, hereId),
    track,
    playing,
    position: positionOf(state, playing, now),
    duration: Number(state.duration || 0),
    shuffle: Boolean(options.shuffling_context),
    repeat: repeatModeOf(options),
    context: state.context_uri || null,
    queue,
    device: active ? active.name : null,
    local: !cluster.active_device_id || cluster.active_device_id === hereId,
  };
};
