export const installDomParser = () => {
  globalThis.DOMParser = class {
    parseFromString(html) {
      return { body: { textContent: html.replace(/<[^>]*>/g, "") } };
    }
  };
};

export class FakeSocket {
  static OPEN = 1;

  constructor(url) {
    this.url = url;
    this.readyState = FakeSocket.OPEN;
    this.sent = [];
    this.closed = false;
    this.onclose = null;
    this.onmessage = null;
  }

  send(data) {
    this.sent.push(data);
  }

  close() {
    this.closed = true;
    this.readyState = 3;
  }

  receive(message) {
    return this.onmessage({ data: typeof message === "string" ? message : JSON.stringify(message) });
  }
}

export const captureTimers = () => {
  const timeouts = [];
  const intervals = [];
  const original = { setTimeout: globalThis.setTimeout, setInterval: globalThis.setInterval };
  const remember = (list) => (callback, delay) => {
    const timer = { callback, delay };
    list.push(timer);
    return timer;
  };
  globalThis.setTimeout = remember(timeouts);
  globalThis.setInterval = remember(intervals);
  return {
    timeouts,
    intervals,
    restore: () => Object.assign(globalThis, original),
  };
};

export const createFakeBrowser = () => {
  const hooks = { sendHeaders: null, requests: [], cookieChanged: [], connect: [], storageChanged: [] };
  const cookies = { sp_dc: "dc", sp_t: "token" };
  const storage = new Map();
  const messages = [];
  let hostListener = null;

  const port = {
    postMessage: (message) => messages.push(message),
    onMessage: { addListener: (listener) => (hostListener = listener) },
  };

  const browser = {
    runtime: {
      connectNative: () => port,
      onConnect: { addListener: (listener) => hooks.connect.push(listener) },
    },
    cookies: {
      get: async ({ name }) => (cookies[name] ? { name, value: cookies[name] } : null),
      onChanged: { addListener: (listener) => hooks.cookieChanged.push(listener) },
    },
    storage: {
      local: {
        get: async (key) => (storage.has(key) ? { [key]: structuredClone(storage.get(key)) } : {}),
        set: async (values) => {
          for (const [key, value] of Object.entries(values)) storage.set(key, structuredClone(value));
        },
      },
      onChanged: { addListener: (listener) => hooks.storageChanged.push(listener) },
    },
    webRequest: {
      onBeforeSendHeaders: { addListener: (listener) => (hooks.sendHeaders = listener) },
      onBeforeRequest: { addListener: (listener, filter) => hooks.requests.push({ listener, filter }) },
    },
  };

  return {
    browser,
    hooks,
    cookies,
    storage,
    port,
    messages,
    host: (request) => hostListener(request),
    events: (type) => messages.filter((message) => message.event === type),
    requestListener: (fragment) => hooks.requests.find((entry) => entry.filter.urls[0].includes(fragment)).listener,
  };
};
