package com.example.cashregister.core.physical;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import static org.hamcrest.core.IsInstanceOf.instanceOf;

/**
 * Tests that {@link FewestPieces#create(java.util.SortedSet)} picks the right kind for a set.
 */
public class FewestPiecesTests {
    /**
     * The made-up, USD-like set {25, 10, 5, 1} is canonical, so largest-first is enough.
     */
    @Test
    public void create_canonical_greedy_test() {
        final FewestPieces fewestPieces = FewestPieces.create(FewestPiecesForTests.usdSet(25, 10, 5, 1));
        MatcherAssert.assertThat(fewestPieces, instanceOf(GreedyFewest.class));
    }

    /**
     * The made-up set {4, 3, 1} is non-canonical, so it needs the tables.
     */
    @Test
    public void create_nonCanonical_table_test() {
        final FewestPieces fewestPieces = FewestPieces.create(FewestPiecesForTests.usdSet(4, 3, 1));
        MatcherAssert.assertThat(fewestPieces, instanceOf(TableFewest.class));
    }
}
