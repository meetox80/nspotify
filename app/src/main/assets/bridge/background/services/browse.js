import { entities } from "../model/entity.js";
import { pickImage } from "../model/images.js";
import { labelOf, populated, section } from "../model/sections.js";

const INTEGRATION = "INTEGRATION_WEB_PLAYER";
const PAGE_URI_PREFIX = "spotify:page:";

const card = (node) => {
  const content = node.content?.data;
  const face = content?.data?.cardRepresentation || content?.cardRepresentation;
  if (!face || !node.uri?.startsWith(PAGE_URI_PREFIX)) return null;
  return {
    uri: node.uri,
    title: face.title.transformedLabel,
    image: face.artwork ? pickImage(face.artwork.sources) : null,
    color: face.backgroundColor ? face.backgroundColor.hex : null,
  };
};

const cardsOf = (sections) => sections.flatMap((entry) => entry.sectionItems.items.map(card)).filter(Boolean);

export const createBrowse = ({ query }) => ({
  categories: async () => {
    const data = await query("browseAll", {
      pagePagination: { offset: 0, limit: 10 },
      sectionPagination: { offset: 0, limit: 99 },
      browseEndUserIntegration: INTEGRATION,
    });
    return { cards: cardsOf(data.browseStart.sections.items) };
  },
  category: async ({ uri }) => {
    const data = await query("browsePage", {
      uri,
      pagePagination: { offset: 0, limit: 30 },
      sectionPagination: { offset: 0, limit: 20 },
      browseEndUserIntegration: INTEGRATION,
      includeEpisodeContentRatingsV2: false,
    });
    const page = data.browse;
    const sections = page.sections.items;
    return {
      title: labelOf(page.header),
      cards: cardsOf(sections),
      sections: populated(sections.map((entry) => section(labelOf(entry.data), entities(entry.sectionItems.items)))),
    };
  },
});
