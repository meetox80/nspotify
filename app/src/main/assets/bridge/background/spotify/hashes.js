const OPERATION = /"([A-Za-z0-9_]+)","(?:query|mutation)","([0-9a-f]{64})"/g;
const LOADER_START = "u.u=e=>";
const LOADER_END = '+".js"';
const CHUNK_MAP = /\{(\d+:"[^{}]*)\}/g;
const MAP_ENTRY = /(\d+):"([^"]*)"/g;

export const extractHashes = (source) =>
  Array.from(source.matchAll(OPERATION), ([, operation, hash]) => [operation, hash]);

const parseMap = (body) => new Map(Array.from(body.matchAll(MAP_ENTRY), ([, id, value]) => [id, value]));

export const locateChunks = (source, base) => {
  const start = source.indexOf(LOADER_START);
  const end = source.indexOf(LOADER_END, start);
  if (start < 0 || end < 0) return [];
  const [names, revisions] = Array.from(source.slice(start, end).matchAll(CHUNK_MAP), ([, body]) => parseMap(body));
  if (!revisions) return [];
  return Array.from(revisions, ([id, revision]) => {
    const name = names.get(id) || id;
    return { name, url: `${base}${name}.${revision}.js` };
  });
};
