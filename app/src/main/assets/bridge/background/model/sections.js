export const section = (title, items) => ({ title, items });

export const populated = (sections) => sections.filter((entry) => entry.items.length);

export const labelOf = (node) => {
  const title = node?.title;
  return title ? title.transformedLabel || title.translatedBaseText || "" : "";
};
