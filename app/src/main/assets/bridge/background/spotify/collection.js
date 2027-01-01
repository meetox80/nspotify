const HEADERS = { "content-type": "application/json" };

export const createCollection =
  ({ client, spclient, account }) =>
  async (path, body) =>
    client.post(`${await spclient()}/collection/v2/${path}`, { username: await account.username(), ...body }, HEADERS);
