package com.example.cashregister.core.calc;

import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.physical.PhysicalConverterMost;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * A change calculator which gives the change in the most pieces: all of the smallest piece, e.g. 0.65 USD as 65
 * pennies; see {@link PhysicalConverterMost}.
 */
@Component(ChangeCalculatorMost.QUALIFIER)
public final class ChangeCalculatorMost extends ChangeCalculatorBase {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.calc.ChangeCalculatorMost";
    /**
     * The name users choose this calculator by; see {@link #getName()}.
     */
    public static final String NAME = "MOST";
    /**
     * See {@link PhysicalConverterMost}.
     */
    private final PhysicalConverterMost physicalConverterMost;

    /**
     * Autowired constructor.
     *
     * @param physicalConverterMost See {@link PhysicalConverterMost}.
     */
    @Autowired
    private ChangeCalculatorMost(final PhysicalConverterMost physicalConverterMost) {
        this.physicalConverterMost = physicalConverterMost;
    }

    /**
     * Returns the change in the most number of physical pieces.
     *
     * @param args The calculate change args.
     *
     * @return The calculate change result.
     */
    @Override
    protected CalculateChangeResult calculateImpl(final CalculateChangeArgs args) {
        final CalculateChangeResult result = this.calculateWith(this.physicalConverterMost, args);
        return result;
    }

    /**
     * Returns {@value #NAME}, the name users choose this calculator by, which gives change in the most pieces.
     *
     * @return {@value #NAME}.
     */
    @Override
    public String getName() {
        return NAME;
    }
}
