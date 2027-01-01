import { entities, headOf } from "../../model/entity.js";
import { plainText } from "../../model/text.js";
import { populated, section } from "../../model/sections.js";

export const createArtistPage =
  ({ query, likes, saved }) =>
  async (uri) => {
    const data = await query("queryArtistOverview", { uri, locale: "", preReleaseV2: false, includePrerelease: false });
    const found = data.artistUnion;
    const head = headOf(found, uri);
    const discography = found.discography || {};
    const listeners = found.stats?.monthlyListeners;
    const [isSaved, tracks] = await Promise.all([
      saved.isSaved(uri),
      likes.mark(entities(discography.topTracks?.items)),
    ]);
    return {
      type: "artist",
      title: head.title,
      subtitle: listeners ? `${listeners.toLocaleString("en")} monthly listeners` : "",
      image: head.image,
      full: head.full,
      context: uri,
      saved: isSaved,
      verified: Boolean(found.profile?.verified),
      biography: plainText(found.profile?.biography?.text || ""),
      tracks,
      total: tracks.length,
      next: tracks.length,
      sections: populated([
        section("Popular releases", entities(discography.popularReleasesAlbums?.items)),
        section("Albums", entities(discography.albums?.items)),
        section("Singles and EPs", entities(discography.singles?.items)),
        section("Fans also like", entities(found.relatedContent?.relatedArtists?.items)),
      ]),
    };
  };
