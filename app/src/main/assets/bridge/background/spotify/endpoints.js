import { HttpError } from "../util/errors.js";

const RESOLVER = "https://apresolve.spotify.com/?type=dealer&type=spclient";

export const createEndpoints = ({ fetch = globalThis.fetch } = {}) => {
  let resolved = null;
  let pending = null;

  const lookup = async () => {
    const response = await fetch(RESOLVER);
    if (!response.ok) throw new HttpError(response.status);
    const found = await response.json();
    resolved = {
      dealer: found.dealer[0],
      spclient: `https://${found.spclient[0].replace(/:443$/, "")}`,
    };
    return resolved;
  };

  const refresh = () => {
    pending ??= lookup().finally(() => {
      pending = null;
    });
    return pending;
  };

  const spclient = async () => (resolved ?? (await refresh())).spclient;

  return { refresh, spclient };
};
