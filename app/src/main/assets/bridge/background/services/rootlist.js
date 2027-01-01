import { addItem, listChanges, publishItem, removeItem } from "../spotify/changes.js";

const DECORATIONS = "revision,length,attributes,timestamp,owner,capabilities";

const isPublished = (entry) => Boolean(entry?.attributes?.public);

export const createRootlist = ({ client, spclient, account }) => {
  const base = async () =>
    `${await spclient()}/playlist/v2/user/${encodeURIComponent(await account.username())}/rootlist`;

  const change = async (operation) => client.post(`${await base()}/changes`, listChanges([operation]));

  const entry = async (uri) => {
    const found = await client.get(`${await base()}?decorate=${DECORATIONS}&bustCache=${Date.now()}`);
    return found?.contents?.items?.find((item) => item.uri === uri) ?? null;
  };

  const published = async (uri) => isPublished(await entry(uri));

  const setPublished = async (uri, on) => {
    if ((await published(uri)) !== on) await change(publishItem(uri, on));
  };

  return {
    add: (uri) => change(addItem(uri)),
    remove: (uri) => change(removeItem(uri)),
    published,
    setPublished,
  };
};
