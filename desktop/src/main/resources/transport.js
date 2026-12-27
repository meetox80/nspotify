(() => {
  const { port, token } = self.nspotifyTransport;
  const listeners = [];
  const queue = [];
  let socket = null;

  const post = (message) => {
    if (socket && socket.readyState === WebSocket.OPEN) socket.send(JSON.stringify(message));
    else queue.push(message);
  };

  const pages = async () => {
    const tabs = await browser.tabs.query({});
    post({ event: "pages", urls: tabs.map((tab) => tab.url) });
  };

  const navigate = async ({ nav, url }) => {
    const tabs = await browser.tabs.query({});
    const [main] = tabs;
    if (nav === "load") await browser.tabs.update(main.id, { url, active: true });
    else if (nav === "reload") await browser.tabs.reload(main.id);
    else if (nav === "open") await browser.tabs.create({ url });
  };

  const connect = () => {
    socket = new WebSocket(`ws://127.0.0.1:${port}/${token}`);
    socket.onopen = () => {
      queue.splice(0).forEach(post);
      pages();
    };
    socket.onmessage = (event) => {
      const message = JSON.parse(event.data);
      if (message.nav) navigate(message).catch((error) => console.warn(message.nav, error));
      else listeners.forEach((listener) => listener(message));
    };
    socket.onclose = () => setTimeout(connect, 500);
  };

  browser.runtime.connectNative = () => ({
    postMessage: post,
    onMessage: { addListener: (listener) => listeners.push(listener) },
    onDisconnect: { addListener: () => {} },
  });

  browser.tabs.onUpdated.addListener((id, change) => {
    if (change.url) pages();
  });
  browser.tabs.onRemoved.addListener(() => setTimeout(pages, 100));
  connect();
})();
