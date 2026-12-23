package dm.generate;

import dm.ai.DmClient;

/** Lets tests outside this package dress a site with {@link SiteDresserTest}'s scripted client. */
public record SiteDresserTestAccess(SiteGenerator.GeneratedSite site) {
    public DmClient client() {
        return new SiteDresserTest.SiteClient(site,
                room -> SiteDresserTest.goodRoomReply(site, room).toString());
    }

    public DmClient client(SiteDressing premise) {
        return new SiteDresserTest.SiteClient(site,
                room -> SiteDresserTest.goodRoomReply(site, room).toString(), premise);
    }
}
