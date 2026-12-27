package com.goodcontent.excavation;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class NearbyFeedIndexTest {
    @Test void picksClosestUsableHorizontalFeedAndIgnoresDistantBuckets() {
        var index = new NearbyFeedIndex<String>();
        var target = new BlockPos(-16, 0, -16);
        index.add(target.offset(-64, 100, 0), "boundary");
        index.add(target.offset(-64, 0, -1), "outside_radius");
        index.add(target.offset(-1, 300, 0), "empty");
        for (int i = 1; i < 1000; i++) index.add(target.offset(i * 128, 0, -100), "distant");
        var visited = new ArrayList<String>();
        assertEquals("boundary", index.nearest(target, feed -> {
            visited.add(feed);
            return !feed.equals("empty");
        }));
        assertTrue(visited.contains("empty"));
        assertFalse(visited.contains("distant"));
        assertFalse(visited.contains("outside_radius"));
    }

    @Test void staleUnloadCannotRemoveTheReplacementAndTiesAreStable() {
        var index = new NearbyFeedIndex<Object>();
        var stale = new Object();
        var replacement = new Object();
        var later = new Object();
        var p = new BlockPos(-16, 0, -17);
        var q = new BlockPos(-18, 10, -17);
        var center = new BlockPos(-17, 0, -17);
        index.add(p, stale);
        index.add(q, later);
        index.add(p, replacement);
        index.remove(p, stale);
        assertSame(replacement, index.nearest(center, ignored -> true));
        index.remove(p, replacement);
        assertSame(later, index.nearest(center, ignored -> true));
        index.remove(q, later);
        assertTrue(index.isEmpty());
    }
}
