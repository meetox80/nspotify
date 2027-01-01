export const chunk = (list, size) => {
  const parts = [];
  for (let start = 0; start < list.length; start += size) parts.push(list.slice(start, start + size));
  return parts;
};

export const mapInBatches = async (list, size, task) => {
  const results = [];
  for (const batch of chunk(list, size)) results.push(...(await Promise.all(batch.map((item) => task(item)))));
  return results;
};
