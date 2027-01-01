import { BridgeError } from "./util/errors.js";

export const createRouter = (groups) => {
  const handlers = new Map();
  for (const group of groups) {
    for (const [name, handler] of Object.entries(group)) {
      if (handlers.has(name)) throw new BridgeError(`Bridge method ${name} is defined twice`);
      handlers.set(name, handler);
    }
  }

  return {
    names: () => [...handlers.keys()],
    dispatch: (method, params) => {
      const handler = handlers.get(method);
      if (!handler) throw new BridgeError(`Unknown bridge method ${method}`);
      return handler(params);
    },
  };
};
