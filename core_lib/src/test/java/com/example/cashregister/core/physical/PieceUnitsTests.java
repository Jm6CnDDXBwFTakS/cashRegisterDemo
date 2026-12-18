package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.CurrencyValue;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests {@link PieceUnits}.
 */
public class PieceUnitsTests {
    /**
     * With a smallest piece of 5 (like FJD's 5 cent coin), the 10 is 2 units and 95 is 19 units.
     */
    @Test
    public void create_unitsOfSmallestPiece_test() {
        final PieceUnits units = PieceUnits.create(FewestPiecesForTests.usdSet(10, 5));

        MatcherAssert.assertThat(units.largestValue(), equalTo(2L));
        MatcherAssert.assertThat(units.value(1), equalTo(1L));
        final CurrencyValue ninetyFiveCents = FewestPiecesForTests.usd(95);
        MatcherAssert.assertThat(units.toUnits(ninetyFiveCents), equalTo(BigInteger.valueOf(19)));
    }

    /**
     * The made-up set {5, 2} (not a real currency): 5 is not a multiple of the smallest piece, 2. Data validation
     * normally rejects such a set first; this checks again, because the arithmetic depends on it.
     */
    @Test
    public void create_CreateNotMultipleOfSmallestException_test() {
        assertThrows(PieceUnits.CreateNotMultipleOfSmallestException.class, () -> {
            PieceUnits.create(FewestPiecesForTests.usdSet(5, 2));
        });
    }
}
