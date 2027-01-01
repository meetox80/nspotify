export const createHost = (port) => {
  const emit = (event, payload = {}) => port.postMessage({ event, ...payload });

  const outcome = async (router, { id, method, params }) => {
    try {
      return { id, result: (await router.dispatch(method, params || {})) || {} };
    } catch (error) {
      console.warn(method, error);
      return { id, error: error.message };
    }
  };

  const serve = (router) => port.onMessage.addListener(async (request) => port.postMessage(await outcome(router, request)));

  return { emit, serve };
};
