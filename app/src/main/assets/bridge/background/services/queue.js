import { BridgeError } from "../util/errors.js";

export const indexOfTrack = (list, uri, uid) => {
  const index = list.findIndex((track) => track.uri === uri && (!uid || track.uid === uid));
  if (index < 0) throw new BridgeError("That song already left the queue");
  return index;
};

export const withoutTrack = (list, { uri, uid }) => list.toSpliced(indexOfTrack(list, uri, uid), 1);

export const movedToFront = (list, { uri, uid }) => {
  const index = indexOfTrack(list, uri, uid);
  return [list[index], ...list.toSpliced(index, 1)];
};

export const createQueue = ({ commands, dealer }) => {
  const edit = async (change) => {
    const state = dealer.cluster?.player_state;
    if (!state) throw new BridgeError("Nothing is playing");
    await commands.send({
      endpoint: "set_queue",
      next_tracks: change([...(state.next_tracks || [])]),
      prev_tracks: state.prev_tracks || [],
      queue_revision: state.queue_revision,
    });
  };

  return {
    enqueue: ({ uri }) => commands.send({ endpoint: "add_to_queue", track: { uri } }),
    unqueue: (track) => edit((list) => withoutTrack(list, track)),
    unqueueMany: ({ items }) => edit((list) => items.reduce(withoutTrack, list)),
    playNext: (track) => edit((list) => movedToFront(list, track)),
  };
};
