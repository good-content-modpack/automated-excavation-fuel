package com.goodcontent.excavation;

import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Synchronous transactions on the server thread. Nested integrations for the same target share a reservation. */
public final class FuelLedger {
    public static final int YIELD = 200, LIMIT = YIELD * 64;
    private int stored, reserved;
    private final Set<Long> active = new HashSet<>();
    public FuelLedger(int units) { stored = Math.max(0, Math.min(LIMIT, units)); }
    public int units() { return stored; }
    public boolean available(long target) { return active.contains(target) || stored > reserved; }
    public int insert(int count, boolean simulate) {
        int accepted = Math.min(Math.max(0, count), (LIMIT - stored) / YIELD);
        if (!simulate) stored += accepted * YIELD;
        return accepted;
    }
    boolean reserve(long target) {
        if (reserved >= stored || !active.add(target)) return false;
        reserved++;
        return true;
    }
    void settle(long target, boolean changed) {
        if (!active.remove(target)) throw new IllegalStateException("Unreserved excavation");
        reserved--;
        if (changed) stored--;
    }
    boolean settleObserved(long target, BooleanSupplier changed) {
        boolean removed = false;
        try {
            removed = changed.getAsBoolean();
        } finally {
            // A failed observation is not proof of a break. Release the claim even then.
            settle(target, removed);
        }
        return removed;
    }
    public <T> T work(long target, Supplier<T> operation, BooleanSupplier changed, T denied) {
        return work(target, operation, changed, denied, () -> {});
    }
    <T> T work(long target, Supplier<T> operation, BooleanSupplier changed, T denied, Runnable debited) {
        if (active.contains(target)) return operation.get();
        if (!reserve(target)) return denied;
        return withCleanup(operation, () -> { if (settleObserved(target, changed)) debited.run(); });
    }
    static <T> T withCleanup(Supplier<T> operation, Runnable cleanup) {
        Throwable failure = null;
        try {
            return operation.get();
        } catch (RuntimeException | Error caught) {
            failure = caught;
            throw caught;
        } finally {
            try { cleanup.run(); }
            catch (RuntimeException | Error caught) {
                if (failure == null) throw caught;
                if (failure != caught) failure.addSuppressed(caught);
            }
        }
    }
}
