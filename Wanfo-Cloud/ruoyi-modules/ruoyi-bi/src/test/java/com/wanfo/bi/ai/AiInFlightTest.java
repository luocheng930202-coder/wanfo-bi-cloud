package com.wanfo.bi.ai;

import com.wanfo.bi.security.*;
import com.wanfo.bi.datasource.CredentialCipher;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiInFlightTest {
    private final AiRunServiceTest fixture = new AiRunServiceTest();
    @Test void revocationDuringModelCallWithholdsAnswer() throws Exception { changeDuringCall(true); }
    @Test void versionChangeDuringModelCallWithholdsAnswer() throws Exception { changeDuringCall(false); }
    private void changeDuringCall(boolean revoke) throws Exception {
        fixture.prepare();
        var changed = new AtomicBoolean();
        when(fixture.tools.execute(any())).thenAnswer(invocation -> {
            if (changed.get() && revoke) throw new BiAccessException(403, "revoked");
            return Map.of("publishedVersion", changed.get() ? 2 : 1);
        });
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        gate(entered, release);
        var service = fixture.service(true);
        var request = fixture.request();
        var pool = Executors.newSingleThreadExecutor();
        try {
            var pending = pool.submit(() -> service.execute(request));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            changed.set(true);
            release.countDown();
            var error = assertThrows(ExecutionException.class, () -> pending.get(5, TimeUnit.SECONDS));
            if (revoke) assertInstanceOf(BiAccessException.class, error.getCause());
            else assertInstanceOf(IllegalStateException.class, error.getCause());
            verify(fixture.runs).finish(eq(request.id()), eq("FAILED"), eq(false), eq(0L), eq(0L), anyLong());
            verify(fixture.runs, never()).finish(anyString(), eq("SUCCEEDED"), anyBoolean(), anyLong(), anyLong(), anyLong());
        } finally { release.countDown(); pool.shutdownNow(); }
    }
    @Test void otherUserCannotCancelActiveRun() throws Exception {
        fixture.prepare();
        var identity = ThreadLocal.withInitial(() -> fixture.actor);
        var service = new AiRunService(fixture.providers, fixture.runs, fixture.tools, fixture.client,
            mock(CredentialCipher.class), fixture.caps, identity::get, new AiSecretFilter(), mock(AiAssetTools.class), true);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        gate(entered, release);
        var request = fixture.request();
        var pool = Executors.newSingleThreadExecutor();
        try {
            var pending = pool.submit(() -> service.execute(request));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            identity.set(new BiActor("test", 8L, "other", 1L, Set.of()));
            assertEquals(Map.of("cancelled", false), service.cancel(request.id()));
            assertFalse(pending.isDone());
            release.countDown();
            assertEquals("owner answer", pending.get(5, TimeUnit.SECONDS).text());
            verify(fixture.runs).finish(eq(request.id()), eq("SUCCEEDED"), eq(true), eq(1L), eq(1L), anyLong());
        } finally { release.countDown(); pool.shutdownNow(); identity.remove(); }
    }
    private void gate(CountDownLatch entered, CountDownLatch release) {
        when(fixture.client.complete(any(), isNull(), anyString())).thenAnswer(invocation -> {
            entered.countDown();
            if (!release.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("test gate timeout");
            return new AiModelClient.Result("owner answer", 1, 1, true);
        });
    }
}
