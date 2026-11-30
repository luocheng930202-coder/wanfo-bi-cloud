package com.wanfo.bi.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DashboardShareServiceTest
{
    @Test void passwordHashIsSaltedAndVerifiable()
    {
        String a = DashboardShareService.hashPassword("secret");
        assertNotNull(a);
        assertNotEquals(a, DashboardShareService.hashPassword("secret"));
        assertTrue(DashboardShareService.matchesPassword("secret",a));assertFalse(DashboardShareService.matchesPassword("wrong",a));
        assertTrue(DashboardShareService.matchesPassword("secret",com.wanfo.bi.security.SecurityDigest.hash("secret")));
        assertNull(DashboardShareService.hashPassword(""));
    }
    @Test void minuteExpiryIsBoundedAndNeverFallsBackToUnlimited() {var now=java.time.Instant.parse("2026-11-21T10:00:00Z");assertEquals(now.plusSeconds(1800),DashboardShareService.expiry(null,30,now).toInstant());assertEquals(now.plusSeconds(60),DashboardShareService.expiry(null,1,now).toInstant());assertNull(DashboardShareService.expiry(0,null,now));assertNull(DashboardShareService.expiry(null,null,now));assertEquals(now.plusSeconds(86400),DashboardShareService.expiry(1,null,now).toInstant());for(int minutes:new int[]{-1,0,1441,Integer.MAX_VALUE})assertThrows(IllegalArgumentException.class,()->DashboardShareService.expiry(null,minutes,now));assertThrows(IllegalArgumentException.class,()->DashboardShareService.expiry(1,30,now));assertThrows(IllegalArgumentException.class,()->DashboardShareService.expiry(0,30,now));assertThrows(IllegalArgumentException.class,()->DashboardShareService.expiry(-1,null,now));assertThrows(IllegalArgumentException.class,()->DashboardShareService.expiry(366,null,now));}
}
