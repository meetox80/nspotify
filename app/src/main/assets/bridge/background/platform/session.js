const ORIGIN = "https://open.spotify.com/";
const SIGN_IN_COOKIE = "sp_dc";

export const createSession = () => {
  const cookie = (name) => browser.cookies.get({ url: ORIGIN, name });

  return {
    cookie,
    isSignedIn: async () => Boolean(await cookie(SIGN_IN_COOKIE)),
    onSignInChange: (listener) =>
      browser.cookies.onChanged.addListener(({ cookie: changed }) => {
        if (changed.name === SIGN_IN_COOKIE) listener();
      }),
  };
};
