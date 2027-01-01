export const createAccount = ({ query }) => {
  let username = null;

  return {
    username() {
      username ??= query("profileAttributes", {})
        .then((data) => data.me.profile.username)
        .catch((error) => {
          username = null;
          throw error;
        });
      return username;
    },
    forget() {
      username = null;
    },
  };
};
