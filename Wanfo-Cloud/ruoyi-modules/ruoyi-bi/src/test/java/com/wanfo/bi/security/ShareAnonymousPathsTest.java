package com.wanfo.bi.security;

import com.wanfo.common.core.utils.ShareAnonymousPaths;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShareAnonymousPathsTest {
    @Test void onlyPublisherShareReadsSkipGatewayLogin() {
        assertTrue(ShareAnonymousPaths.allows("/bi/share/abc/view"));
        assertTrue(ShareAnonymousPaths.allows("/bi/share/abc/panels/p1/data"));
        assertTrue(ShareAnonymousPaths.allows("/bi/share/abc/controls/c1/options?revision=1"));
        assertTrue(ShareAnonymousPaths.allows("/bi/share/abc/media/3f261843-15e7-43ba-a6ee-2f25ece5b32a/content"));
        assertFalse(ShareAnonymousPaths.allows("/bi/share/abc/media/3f261843-15e7-43ba-a6ee-2f25ece5b32a/delete"));
        assertFalse(ShareAnonymousPaths.allows("/bi/share/abc"));
        assertFalse(ShareAnonymousPaths.allows("/bi/dashboard/1/shares"));
        assertFalse(ShareAnonymousPaths.allows("/bi/share/abc/panels/p1/data/extra"));
        assertTrue(ShareAnonymousPaths.allows("/bi/geo/regions"));
        assertTrue(ShareAnonymousPaths.allows("/bi/geo/china-provinces"));
        assertFalse(ShareAnonymousPaths.allows("/bi/geo"));
        assertFalse(ShareAnonymousPaths.allows("/bi/geo/regions/extra"));
    }
}
