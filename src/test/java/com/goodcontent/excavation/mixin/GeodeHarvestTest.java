package com.goodcontent.excavation.mixin;

import com.goodcontent.excavation.HarvestSelection;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class GeodeHarvestTest {
    @Test void unloadedCandidatesAreNotReadAndIneligibleStatesDoNotConsultFeeds() {
        var reads = new AtomicInteger();
        var lookups = new AtomicInteger();
        for (int i = 0; i < 100; i++) {
            assertEquals("air", HarvestSelection.select(false, () -> {
                reads.incrementAndGet(); return "mature";
            }, "mature"::equals, () -> { lookups.incrementAndGet(); return true; }, "air"));
            assertEquals("stone", HarvestSelection.select(true, () -> {
                reads.incrementAndGet(); return "stone";
            }, "mature"::equals, () -> { lookups.incrementAndGet(); return true; }, "air"));
        }
        assertEquals(100, reads.get());
        assertEquals(0, lookups.get());
    }

    @Test void onlyFundedMatureCandidatesMayReachNativeHarvest() {
        assertEquals("air", HarvestSelection.select(true, () -> "mature", "mature"::equals, () -> false, "air"));
        assertEquals("mature", HarvestSelection.select(true, () -> "mature", "mature"::equals, () -> true, "air"));
    }
}
