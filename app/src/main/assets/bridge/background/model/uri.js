const segments = (uri) => uri.split(":");

export const typeOf = (uri) => segments(uri)[1];

export const idOf = (uri) => segments(uri).at(-1);

export const userOf = (uri) => segments(uri)[2];

export const kindOf = (uri) => {
  const [, type, , qualifier] = segments(uri);
  return type === "user" && (qualifier === "folder" || qualifier === "collection") ? qualifier : type;
};

export const routeOf = (uri) => {
  const [, type, , qualifier] = segments(uri);
  if (type === "collection" || qualifier === "collection") return "collection";
  if (type === "playlist" || qualifier === "playlist") return "playlist";
  return type;
};

export const isPlayable = (uri) => /^spotify:(track|episode):/.test(uri);
