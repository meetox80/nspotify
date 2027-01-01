const SOURCE = { source: { client: "WEBPLAYER" } };

const newItem = (uri) => ({
  uri,
  attributes: { timestamp: String(Date.now()), formatAttributes: [], availableSignals: [] },
});

export const listChanges = (ops) => ({
  deltas: [{ ops, info: SOURCE }],
  wantResultingRevisions: false,
  wantSyncResult: false,
  nonces: [],
});

export const updateListAttributes = (values) => ({
  kind: "UPDATE_LIST_ATTRIBUTES",
  updateListAttributes: {
    newAttributes: { values: { ...values, formatAttributes: [], pictureSize: [] }, noValue: [] },
  },
});

export const addItem = (uri) => ({ kind: "ADD", add: { addFirst: true, items: [newItem(uri)] } });

export const removeItem = (uri) => ({ kind: "REM", rem: { itemsAsKey: true, items: [{ uri }] } });

export const publishItem = (uri, on) => ({
  kind: "UPDATE_ITEM_ATTRIBUTES",
  updateItemAttributes: {
    newAttributes: { values: { public: on, formatAttributes: [], availableSignals: [] }, noValue: [] },
    item: { uri },
  },
});

export const newPlaylist = (name) => ({ ops: [updateListAttributes({ name })], info: SOURCE });
