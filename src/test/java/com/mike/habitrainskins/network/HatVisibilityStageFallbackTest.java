package com.mike.habitrainskins.network;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class HatVisibilityStageFallbackTest {

    @BeforeEach
    @AfterEach
    void resetWarning() {
        HatVisibility.resetStatsBridgeWarningForTest();
    }

    @Test
    void resolvesStagesWhenUpstreamStatsAvailable() {
        assertEquals(0, HatVisibility.resolveStageOrUnavailable(() -> 0));
        assertEquals(1, HatVisibility.resolveStageOrUnavailable(() -> 100));
        assertEquals(2, HatVisibility.resolveStageOrUnavailable(() -> 1000));
        assertEquals(3, HatVisibility.resolveStageOrUnavailable(() -> 2001));
        assertFalse(HatVisibility.hasWarnedStatsBridgeForTest());
    }

    @Test
    void returnsUnavailableAndWarnsOnceOnLinkageOrRuntimeFailure() {
        assertEquals(HatVisibility.STAGE_UNAVAILABLE,
                HatVisibility.resolveStageOrUnavailable(() -> {
                    throw new NoClassDefFoundError("io/wifi/starrailexpress/contract/match/PlayerMatchStats");
                }));
        assertTrue(HatVisibility.hasWarnedStatsBridgeForTest());

        assertEquals(HatVisibility.STAGE_UNAVAILABLE,
                HatVisibility.resolveStageOrUnavailable(() -> {
                    throw new IllegalStateException("stats unavailable");
                }));
        assertTrue(HatVisibility.hasWarnedStatsBridgeForTest());
        assertEquals(HatVisibility.STAGE_UNAVAILABLE, HatVisibility.resolveStageOrUnavailable(null));
    }

    @Test
    void stageCacheSkipsBogusZeroBroadcastWhenUnavailableAndEvictsOnlyStaleEntries() {
        Map<UUID, Integer> cache = new HashMap<>();
        UUID playerId = UUID.randomUUID();

        // Persistent unavailable state never seeds cache and never broadcasts 0.
        assertNull(HatVisibility.updateStageCache(cache, playerId, HatVisibility.STAGE_UNAVAILABLE));
        assertFalse(cache.containsKey(playerId));

        // Transitioning into valid stages broadcasts on change only.
        assertEquals(2, HatVisibility.updateStageCache(cache, playerId, 2));
        assertNull(HatVisibility.updateStageCache(cache, playerId, 2));
        assertEquals(3, HatVisibility.updateStageCache(cache, playerId, 3));

        // Becoming unavailable after having a synced stage emits a single eviction (-1).
        assertEquals(HatVisibility.STAGE_UNAVAILABLE,
                HatVisibility.updateStageCache(cache, playerId, HatVisibility.STAGE_UNAVAILABLE));
        assertFalse(cache.containsKey(playerId));
        assertNull(HatVisibility.updateStageCache(cache, playerId, HatVisibility.STAGE_UNAVAILABLE));

        // Recovering broadcasts the fresh stage again.
        assertEquals(1, HatVisibility.updateStageCache(cache, playerId, 1));
    }
}
