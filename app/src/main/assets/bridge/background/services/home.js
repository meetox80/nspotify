import { entities } from "../model/entity.js";
import { labelOf, populated, section } from "../model/sections.js";

export const createHome = ({ query, session }) => ({
  home: async () => {
    const token = await session.cookie("sp_t");
    const data = await query("home", {
      homeEndUserIntegration: "INTEGRATION_WEB_PLAYER",
      includeHomeChapterVideoCards: false,
      timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      sp_t: token?.value ?? "",
      facet: "",
      sectionItemsLimit: 10,
      includeEpisodeContentRatingsV2: false,
    });
    const { greeting, sectionContainer } = data.home;
    const sections = sectionContainer.sections.items.map((item) =>
      section(labelOf(item.data), entities(item.sectionItems?.items)),
    );
    return {
      title: greeting?.transformedLabel || greeting?.translatedBaseText || "Home",
      sections: populated(sections),
    };
  },
});
