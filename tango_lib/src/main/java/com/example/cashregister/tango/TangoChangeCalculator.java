package com.example.cashregister.tango;

import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.calc.ChangeCalculatorBase;
import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.physical.PhysicalConverterBase;
import com.example.cashregister.core.physical.PhysicalConverterFewest;
import com.example.cashregister.core.physical.PhysicalConverterRandom;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigInteger;

/**
 * The {@value #NAME} change calculator, the rule of the project's original brief: change in the fewest pieces, except
 * when the owed amount, in minor units, is divisible by the random change divisor
 * ({@link TangoProperties#getRandomChangeDivisor()}, 3 by default); then a random mix of pieces.
 * <p>
 * Minor units, not whole amounts: with a divisor of 3, owing 1.50 USD (150 cents) takes the random path, and owing
 * 1.01 USD (101 cents) does not. Each path is a converter of core_lib ({@link PhysicalConverterFewest},
 * {@link PhysicalConverterRandom}); this class only picks one.
 */
@Component(TangoChangeCalculator.QUALIFIER)
public final class TangoChangeCalculator extends ChangeCalculatorBase {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.tango.TangoChangeCalculator";
    /**
     * The name users choose this calculator by; see {@link #getName()}.
     */
    public static final String NAME = "TANGO";
    /**
     * See {@link TangoProperties}.
     */
    private final TangoProperties tangoProperties;
    /**
     * See {@link PhysicalConverterFewest}.
     */
    private final PhysicalConverterFewest physicalConverterFewest;
    /**
     * See {@link PhysicalConverterRandom}.
     */
    private final PhysicalConverterRandom physicalConverterRandom;

    /**
     * Autowired constructor.
     *
     * @param tangoProperties See {@link TangoProperties}.
     * @param physicalConverterFewest See {@link PhysicalConverterFewest}.
     * @param physicalConverterRandom See {@link PhysicalConverterRandom}.
     */
    @Autowired
    private TangoChangeCalculator(
            final TangoProperties tangoProperties,
            final PhysicalConverterFewest physicalConverterFewest,
            final PhysicalConverterRandom physicalConverterRandom) {
        this.tangoProperties = tangoProperties;
        this.physicalConverterFewest = physicalConverterFewest;
        this.physicalConverterRandom = physicalConverterRandom;
    }

    /**
     * Picks the converter by the rule in the class comment, then calculates with it. The divisor is read on each call,
     * so a changed setting applies to the next row.
     *
     * @param args The calculate change args.
     *
     * @return The calculate change result.
     */
    @Override
    protected CalculateChangeResult calculateImpl(final CalculateChangeArgs args) {
        final CurrencyValue owed = args.getOwed();
        final BigInteger randomChangeDivisor = this.tangoProperties.getRandomChangeDivisor();
        final PhysicalConverterBase converter;
        if (owed.isDivisibleBy(randomChangeDivisor)) {
            converter = this.physicalConverterRandom;
        }
        else {
            converter = this.physicalConverterFewest;
        }
        final CalculateChangeResult result = this.calculateWith(converter, args);
        return result;
    }

    /**
     * Returns {@value #NAME}, the name users choose this calculator by, which gives change by the Tango rules.
     *
     * @return {@value #NAME}.
     */
    @Override
    public String getName() {
        return NAME;
    }
}
