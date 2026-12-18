package com.example.cashregister.core.calc;

import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.physical.PhysicalConverterFewest;
import com.example.cashregister.core.physical.PhysicalSetMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * A change calculator which gives the change in the fewest pieces, e.g. 0.65 USD as two quarters, a dime and a nickel.
 * <p>
 * The answer is always the true fewest, for every physical currency set, not only for the usual ones: always taking
 * the largest piece that fits ("greedy") is not enough for some currencies, e.g. TJS. How the fewest is found, and
 * why, is in {@linkplain com.example.cashregister.core.physical the description of the physical package}.
 * <p>
 * This class only computes the difference to give back, and hands it to {@link PhysicalConverterFewest}, which uses
 * the fewest pieces finder that {@link PhysicalSetMap} built for the currency's set when it loaded it.
 * <p>
 * When more than one answer has the fewest pieces, which one is given is not specified; e.g. for a set with
 * pieces {4, 3, 2, 1}, 6 could be 4 + 2 or 3 + 3.
 *
 * @see ChangeCalculatorBase
 */
@Component(ChangeCalculatorFewest.QUALIFIER)
public final class ChangeCalculatorFewest extends ChangeCalculatorBase {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.calc.ChangeCalculatorFewest";
    /**
     * The name users choose this calculator by; see {@link #getName()}.
     */
    public static final String NAME = "FEWEST";
    /**
     * See {@link PhysicalConverterFewest}.
     */
    private final PhysicalConverterFewest physicalConverterFewest;

    /**
     * Autowired constructor.
     *
     * @param physicalConverterFewest See {@link PhysicalConverterFewest}.
     */
    @Autowired
    private ChangeCalculatorFewest(final PhysicalConverterFewest physicalConverterFewest) {
        this.physicalConverterFewest = physicalConverterFewest;
    }

    /**
     * Returns the change in the fewest number of physical pieces.
     *
     * @param args The calculate change args.
     *
     * @return The calculate change result.
     */
    @Override
    protected CalculateChangeResult calculateImpl(final CalculateChangeArgs args) {
        final CalculateChangeResult result = this.calculateWith(this.physicalConverterFewest, args);
        return result;
    }

    /**
     * Returns {@value #NAME}, the name users choose this calculator by, which gives change in the fewest pieces.
     *
     * @return {@value #NAME}.
     */
    @Override
    public String getName() {
        return NAME;
    }
}
