package com.example.cashregister.core.input;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * An input parser for args the caller already has: it returns the one args it is given, as a list, validated. A test
 * helper, so a test can run one args through the whole workflow; a Spring component, found by the test
 * configuration's scan of this package.
 */
@Component(InputParserPassThroughSingle.QUALIFIER)
public class InputParserPassThroughSingle extends InputParserBase<CalculateChangeArgs> {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.input.InputParserPassThroughSingle";

    /**
     * Creates the one instance; only Spring calls it.
     */
    public InputParserPassThroughSingle() {
    }

    /**
     * Passes through the provided calculate change args.
     *
     * @param calculateChangeArgs The calculate change args to pass through.
     *
     * @return The passed through calculate change args.
     */
    @Override
    protected List<CalculateChangeArgs> parseImpl(final CalculateChangeArgs calculateChangeArgs) {
        return Collections.singletonList(calculateChangeArgs);
    }
}
