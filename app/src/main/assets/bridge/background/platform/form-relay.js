const PORT_NAME = "form";

export const createFormRelay = ({ emit }) => {
  let port = null;

  const adopt = (candidate) => {
    port = candidate;
    candidate.onMessage.addListener((state) => emit("form", state));
    candidate.onDisconnect.addListener(() => {
      if (port !== candidate) return;
      port = null;
      emit("form", { gone: true });
    });
  };

  return {
    listen: () =>
      browser.runtime.onConnect.addListener((candidate) => {
        if (candidate.name === PORT_NAME) adopt(candidate);
      }),
    handlers: {
      form: async ({ values, click }) => port?.postMessage({ values, click }),
    },
  };
};
