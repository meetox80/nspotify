import { HttpError, RateLimitedError, SessionExpiredError } from "../util/errors.js";

const READY_TIMEOUT = 20_000;
const NOT_READY = "Spotify isn't ready yet";
const DEFAULT_HEADERS = { accept: "application/json", "content-type": "application/json;charset=UTF-8" };

export const createClient = ({ credentials, onExpired, fetch = globalThis.fetch, readyTimeout = READY_TIMEOUT }) => {
  const request = async (method, url, { body, headers } = {}) => {
    await credentials.ready(readyTimeout, NOT_READY);
    const response = await fetch(url, {
      method,
      headers: { ...DEFAULT_HEADERS, ...headers, ...credentials.headers() },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    if (response.status === 401) {
      credentials.revoke();
      onExpired();
      throw new SessionExpiredError();
    }
    if (response.status === 429) throw new RateLimitedError();
    if (!response.ok) throw new HttpError(response.status);
    return (response.headers.get("content-type") || "").includes("json") ? response.json() : null;
  };

  return {
    get: (url) => request("GET", url),
    post: (url, body, headers) => request("POST", url, { body, headers }),
    put: (url, body, headers) => request("PUT", url, { body, headers }),
  };
};
