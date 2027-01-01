import { Blocklist } from "./connect/blocklist.js";
import { createCommands } from "./connect/commands.js";
import { Dealer } from "./connect/dealer.js";
import { createDetails } from "./connect/details.js";
import { createFeed } from "./connect/feed.js";
import { Presence } from "./connect/presence.js";
import { createHost } from "./host.js";
import { createFormRelay } from "./platform/form-relay.js";
import { createSession } from "./platform/session.js";
import { createStore } from "./platform/store.js";
import { observeTraffic } from "./platform/traffic.js";
import { createRouter } from "./router.js";
import { createAccount } from "./spotify/account.js";
import { HashCatalog } from "./spotify/catalog.js";
import { createClient } from "./spotify/client.js";
import { createCollection } from "./spotify/collection.js";
import { Credentials } from "./spotify/credentials.js";
import { createEndpoints } from "./spotify/endpoints.js";
import { createPathfinder } from "./spotify/pathfinder.js";
import { createBlocking } from "./services/blocking.js";
import { createBrowse } from "./services/browse.js";
import { createEqualizer } from "./services/equalizer.js";
import { createHome } from "./services/home.js";
import { createLibrary } from "./services/library.js";
import { createLifecycle } from "./services/lifecycle.js";
import { createLikes } from "./services/likes.js";
import { createPages } from "./services/pages/index.js";
import { createPlayback } from "./services/playback.js";
import { createPlaylists } from "./services/playlists.js";
import { createProfile } from "./services/profile.js";
import { createQueue } from "./services/queue.js";
import { createReleases } from "./services/releases.js";
import { createRootlist } from "./services/rootlist.js";
import { createSaved } from "./services/saved.js";
import { createSearch } from "./services/search.js";
import { createTracks } from "./services/tracks.js";
import { Cell } from "./util/cell.js";

export const createBridge = (port) => {
  const { emit, serve } = createHost(port);
  const credentials = new Credentials();
  const webPlayer = new Cell();
  const webDevice = new Cell();
  const presence = new Presence();
  const session = createSession();
  const store = createStore();
  const endpoints = createEndpoints();
  const { spclient } = endpoints;
  const client = createClient({ credentials, onExpired: () => emit("expired") });
  const query = createPathfinder({ client, hashes: new HashCatalog({ webPlayer, store }) });
  const account = createAccount({ query });

  const dealer = new Dealer({ credentials, endpoints, client, session, presence });
  const replay = () => dealer.replay();
  const commands = createCommands({ client, endpoints, dealer, webDevice, emit });
  const blocklist = new Blocklist({
    collection: createCollection({ client, spclient, account }),
    commands,
    webDevice,
    emit,
  });
  const likes = createLikes({ query });
  const feed = createFeed({ emit, details: createDetails({ query }), likes, blocklist, presence, dealer, webDevice });

  dealer.on("open", async () => {
    await blocklist.load();
    if (dealer.cluster) await blocklist.enforce(dealer.cluster);
  });
  dealer.on("cluster", (cluster) => {
    void blocklist.enforce(cluster);
    return feed(cluster);
  });

  const library = createLibrary({ query, account });
  const rootlist = createRootlist({ client, spclient, account });
  const saved = createSaved({ query, likes, library, rootlist, replay });
  const lifecycle = createLifecycle({ emit, session, credentials, dealer, presence, query });
  const form = createFormRelay({ emit });

  const router = createRouter([
    createPlayback({ commands }),
    createQueue({ commands, dealer }),
    createPages({ query, client, spclient, likes, saved, account }),
    createPlaylists({ query, client, spclient, rootlist, library }),
    createBlocking({ blocklist, query, replay }),
    createEqualizer({ store }),
    createHome({ query, session }),
    createSearch({ query, likes }),
    createProfile({ query, client, spclient }),
    createBrowse({ query }),
    createReleases({ query }),
    createTracks({ query, client, spclient }),
    library.handlers,
    saved.handlers,
    lifecycle.handlers,
    form.handlers,
  ]);

  const start = () => {
    observeTraffic({
      credentials,
      webPlayer,
      onFreshToken: () => void dealer.connect(),
      onDevice: (device) => {
        webDevice.set(device);
        emit("ready");
      },
    });
    session.onSignInChange(() => {
      account.forget();
      void lifecycle.publishSession();
    });
    form.listen();
    serve(router);
    void lifecycle.publishSession();
  };

  return { router, start };
};
