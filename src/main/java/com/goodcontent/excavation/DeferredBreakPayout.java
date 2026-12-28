package com.goodcontent.excavation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Invocation-local loot publication; compute native loot before a break, expose it only after a paid removal. */
public final class DeferredBreakPayout<T> {
    private Supplier<T> pendingInsertion;
    private List<Runnable> payouts = new ArrayList<>();

    public void insert(Supplier<T> insertion) {
        if (pendingInsertion != null) throw new IllegalStateException("Unpaired crusher loot insertion");
        pendingInsertion = insertion;
    }

    public void spawn(T stack, Consumer<T> spawn) {
        var insertion = pendingInsertion;
        pendingInsertion = null;
        payouts.add(() -> spawn.accept(insertion == null ? stack : insertion.get()));
    }

    public void finish(boolean removed) {
        var result = payouts;
        payouts = new ArrayList<>();
        pendingInsertion = null;
        if (removed) for (var publish : result) publish.run();
    }
}
