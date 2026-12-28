package com.goodcontent.excavation;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DeferredBreakPayoutTest {
    @Test void vetoedBreakNeverInsertsOrSpawnsAndDoesNotLeakToTheNextCandidate() {
        var output = new ArrayList<Integer>();
        var batch = new DeferredBreakPayout<Integer>();
        batch.insert(() -> fail("Rejected target must not hand anything to a chest"));
        batch.spawn(9, output::add);
        batch.finish(false);
        batch.finish(true);
        assertTrue(output.isEmpty());
    }

    @Test void paidRemovalUsesNativeInsertionRemainderOrFullGroundDropExactlyOnce() {
        var output = new ArrayList<Integer>();
        var batch = new DeferredBreakPayout<Integer>();
        batch.insert(() -> { output.add(7); return 2; });
        batch.spawn(9, output::add);
        batch.spawn(4, output::add);
        assertTrue(output.isEmpty());
        batch.finish(true);
        batch.finish(true);
        assertEquals(List.of(7, 2, 4), output);
    }
}
