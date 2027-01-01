export const reply = {
  json: (body, status = 200) =>
    new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } }),
  text: (body, status = 200) => new Response(body, { status, headers: { "content-type": "text/plain" } }),
  empty: (status = 204) => new Response(null, { status }),
};

export const createNetwork = (route) => {
  const requests = [];

  const fetch = async function (url, init = {}) {
    if (this !== undefined && this !== globalThis) {
      throw new TypeError("'fetch' called on an object that does not implement interface Window.");
    }
    const body = init.body ? JSON.parse(init.body) : undefined;
    const request = { url: String(url), method: init.method || "GET", headers: init.headers || {}, body };
    requests.push(request);
    return route(request) ?? reply.json({}, 404);
  };

  return { fetch, requests, clear: () => (requests.length = 0) };
};
