export const NOW = 1_700_000_000_000;

export const sources = (name, widths = [64, 300, 640]) =>
  widths.map((width) => ({ url: `https://images.example/${name}/${width}`, width }));

export const track = (number, extra = {}) => ({
  uri: `spotify:track:t${number}`,
  name: `Track ${number}`,
  artists: { items: [{ uri: `spotify:artist:a${number}`, profile: { name: `Artist ${number}` } }] },
  albumOfTrack: { uri: `spotify:album:al${number}`, coverArt: { sources: sources(`al${number}`) } },
  trackDuration: { totalMilliseconds: 1000 * number },
  playcount: String(number * 10),
  contentRating: { label: number % 2 ? "EXPLICIT" : "NONE" },
  ...extra,
});

export const album = (number) => ({
  uri: `spotify:album:al${number}`,
  name: `Album ${number}`,
  artists: { items: [{ uri: `spotify:artist:a${number}`, profile: { name: `Artist ${number}` } }] },
  coverArt: { sources: sources(`al${number}`) },
  date: { year: 2000 + number, isoString: `${2000 + number}-05-06T00:00:00Z` },
});

export const artist = (number) => ({
  uri: `spotify:artist:a${number}`,
  profile: { name: `Artist ${number}`, verified: true },
  visuals: { avatarImage: { sources: sources(`a${number}`) } },
});

export const playlist = (number, extra = {}) => ({
  uri: `spotify:playlist:p${number}`,
  name: `Playlist ${number}`,
  ownerV2: { data: { name: "Owner Name", username: number === 1 ? "me_user" : "someone" } },
  images: { items: [{ sources: sources(`p${number}`) }] },
  ...extra,
});

export const cluster = (overrides = {}, state = {}) => ({
  active_device_id: "web-dev",
  devices: {
    "web-dev": { name: "Web Player", device_type: "COMPUTER", volume: 32768, capabilities: {} },
    phone: { name: "Phone", device_type: "SMARTPHONE", volume: 65535, capabilities: { disable_volume: true } },
    ghost: { name: "Ghost", device_type: "SPEAKER", volume: 0, capabilities: { hidden: true } },
  },
  player_state: {
    is_playing: true,
    is_paused: false,
    timestamp: String(NOW - 2000),
    position_as_of_timestamp: "5000",
    duration: "200000",
    track: {
      uri: "spotify:track:t1",
      uid: "uid1",
      metadata: {
        title: "Meta One",
        artist_name: "Meta Artist",
        album_uri: "spotify:album:al1",
        image_url: "spotify:image:img1",
        duration: "1000",
        is_explicit: "true",
        artist_uri: "spotify:artist:a1",
      },
    },
    next_tracks: [
      { uri: "spotify:track:t2", uid: "n2", metadata: { title: "Blocked artist", artist_uri: "spotify:artist:ban1" } },
      { uri: "spotify:track:t3", uid: "n3", metadata: { title: "Meta Three", album_title: "Some Album" } },
      { uri: "spotify:episode:e9", uid: "n4", metadata: { title: "Episode Nine", artist_name: "Host" } },
      { uri: "spotify:ad:x", uid: "n5" },
    ],
    prev_tracks: [{ uri: "spotify:track:t0", uid: "p0" }],
    options: { shuffling_context: true, repeating_context: true },
    context_uri: "spotify:album:al1",
    playback_id: "pb1",
    queue_revision: "rev1",
    ...state,
  },
  ...overrides,
});
