const IMAGE_SCHEME = "spotify:image:";
const IMAGE_HOST = "https://i.scdn.co/image/";
const PREFERRED_WIDTH = 300;

const widthOf = (source) => source.width || 0;

export const pickImage = (sources) => {
  if (!sources?.length) return null;
  const ascending = [...sources].sort((a, b) => widthOf(a) - widthOf(b));
  return (ascending.find((source) => widthOf(source) >= PREFERRED_WIDTH) || ascending.at(-1)).url;
};

export const largestImage = (sources) =>
  sources?.length ? [...sources].sort((a, b) => widthOf(b) - widthOf(a))[0].url : null;

export const imageUrl = (value) =>
  value?.startsWith(IMAGE_SCHEME) ? `${IMAGE_HOST}${value.slice(IMAGE_SCHEME.length)}` : value || null;
