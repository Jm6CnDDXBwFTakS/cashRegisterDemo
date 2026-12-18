package com.example.cashregister.core.calc;

import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.physical.PhysicalConverterRandom;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * A change calculator which gives the change as a random mix of pieces, e.g. 0.30 USD as three dimes one time and as
 * a quarter and a nickel the next; see {@link PhysicalConverterRandom}.
 */
@Component(ChangeCalculatorRandom.QUALIFIER)
public final class ChangeCalculatorRandom extends ChangeCalculatorBase {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.calc.ChangeCalculatorRandom";
    /**
     * The name users choose this calculator by; see {@link #getName()}.
     */
    public static final String NAME = "RANDOM";
    /**
     * See {@link PhysicalConverterRandom}.
     */
    private final PhysicalConverterRandom physicalConverterRandom;

    /**
     * Autowired constructor.
     *
     * @param physicalConverterRandom See {@link PhysicalConverterRandom}.
     */
    @Autowired
    private ChangeCalculatorRandom(final PhysicalConverterRandom physicalConverterRandom) {
        this.physicalConverterRandom = physicalConverterRandom;
    }

    /**
     * Returns the change in a random combination of physical pieces.
     *
     * @param args The calculate change args.
     *
     * @return The calculate change result.
     */
    @Override
    protected CalculateChangeResult calculateImpl(final CalculateChangeArgs args) {
        final CalculateChangeResult result = this.calculateWith(this.physicalConverterRandom, args);
        return result;
    }

    /**
     * Returns {@value #NAME}, the name users choose this calculator by, which gives change as a random mix of pieces.
     *
     * @return {@value #NAME}.
     */
    @Override
    public String getName() {
        return NAME;
    }
}
