package com.goodcontent.excavation;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Load guard precedes native state reads; fuel lookup is only for harvestable candidates. */
public final class HarvestSelection {
    private HarvestSelection() {}

    public static <T> T select(boolean loaded, Supplier<T> read, Predicate<T> eligible,
                               BooleanSupplier ready, T unavailable) {
        if (!loaded) return unavailable;
        T candidate = read.get();
        return eligible.test(candidate) && !ready.getAsBoolean() ? unavailable : candidate;
    }
}
