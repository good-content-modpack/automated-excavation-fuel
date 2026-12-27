package com.goodcontent.excavation;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class FuelLedgerTest {
    @Test void oneCrystalAndAStack() {
        FuelLedger ledger = new FuelLedger(0);
        assertEquals(64,ledger.insert(65,true));
        assertEquals(0,ledger.units());
        assertEquals(1,ledger.insert(1,false));
        for (int i=0; i<200; i++) assertTrue(ledger.work(i,()->true,()->true,false));
        assertFalse(ledger.work(0,()->fail("unfunded"),()->true,false));
        assertEquals(64,ledger.insert(64,false));
        assertEquals(12800,ledger.units());
    }
    @Test void crystalRequiresAWholeCrystalsWorthOfCapacity() {
        var almostFull = new FuelLedger(FuelLedger.LIMIT - 1);
        assertEquals(0,almostFull.insert(1,true));
        assertEquals(0,almostFull.insert(1,false));
        assertEquals(FuelLedger.LIMIT - 1,almostFull.units());
        var space = new FuelLedger(FuelLedger.LIMIT - FuelLedger.YIELD);
        assertEquals(1,space.insert(2,true));
        assertEquals(FuelLedger.LIMIT - FuelLedger.YIELD,space.units());
        assertEquals(1,space.insert(2,false));
        assertEquals(FuelLedger.LIMIT,space.units());
    }
    @Test void noDropIsStillWorkButDenialIsFree() {
        var ledger = new FuelLedger(1);
        ledger.work(1,()->null,()->false,null);
        assertEquals(1,ledger.units());
        ledger.work(1,()->null,()->true,null);
        assertEquals(0,ledger.units());
    }
    @Test void nestedIntegrationsShareOneReservationWithoutOverdraft() {
        var ledger = new FuelLedger(1);
        for (boolean outerChanged : new boolean[]{false,true}) {
            ledger.work(1,()->{
                assertTrue(ledger.work(1,()->true,()->fail("nested work settled outer claim"),false));
                assertEquals(1,ledger.units());
                assertFalse(ledger.work(2,()->fail("double spend"),()->true,false));
                return null;
            },()->outerChanged,null);
            assertEquals(outerChanged ? 0 : 1,ledger.units());
        }
    }
    @Test void batchHoldsItsBudgetUntilEveryTargetIsSettled() {
        var ledger = new FuelLedger(2);
        assertTrue(ledger.reserve(1));
        assertFalse(ledger.reserve(1));
        assertTrue(ledger.reserve(2));
        assertFalse(ledger.reserve(3));
        ledger.settle(1,false);
        assertTrue(ledger.reserve(3));
        ledger.settle(2,true);
        ledger.settle(3,false);
        assertEquals(1,ledger.units());
        assertThrows(IllegalStateException.class,()->ledger.settle(3,true));
    }
    @Test void failureReleasesReservationAndAccountsForActualChange() {
        var ledger = new FuelLedger(1);
        for (boolean changed : new boolean[]{false,true}) {
            var operationFailure = new IllegalStateException("operation");
            assertSame(operationFailure,assertThrows(IllegalStateException.class,
                ()->ledger.work(1,()->{throw operationFailure;},()->changed,null)));
            assertEquals(changed?0:1,ledger.units());
            assertEquals(!changed,ledger.available(2));
            assertEquals(!changed,ledger.available(1));
        }
    }
    @Test void throwingObservationReleasesTheClaimWithoutChargingUnprovenWork() {
        var ledger = new FuelLedger(1);
        var probe = new IllegalStateException("failed state lookup");
        assertSame(probe,assertThrows(IllegalStateException.class,
            ()->ledger.work(1,()->true,()->{throw probe;},false,()->fail("unproven debit"))));
        assertEquals(1,ledger.units());
        assertTrue(ledger.available(2));
        assertTrue(ledger.reserve(1), "Original target must not retain a stale active claim");
        ledger.settle(1,false);

        var operation = new IllegalArgumentException("operation failed");
        assertSame(operation,assertThrows(IllegalArgumentException.class,
            ()->ledger.work(1,()->{throw operation;},()->{throw probe;},false)));
        assertArrayEquals(new Throwable[]{probe},operation.getSuppressed());
        assertTrue(ledger.work(2,()->true,()->true,false));
        assertEquals(0,ledger.units());
    }
}
