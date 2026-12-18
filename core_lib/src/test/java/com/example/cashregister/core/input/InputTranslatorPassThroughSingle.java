package com.example.cashregister.core.input;

import org.springframework.stereotype.Component;

/**
 * An input translator for args the caller already has: it passes them on unchanged, to
 * {@link InputParserPassThroughSingle}. A test helper, so a test can run one args through the whole workflow; a Spring
 * component, found by the test configuration's scan of this package.
 */
@Component(InputTranslatorPassThroughSingle.QUALIFIER)
public class InputTranslatorPassThroughSingle extends InputTranslatorBase<CalculateChangeArgs, CalculateChangeArgs> {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.input.InputTranslatorPassThroughSingle";

    /**
     * Creates the one instance; only Spring calls it.
     */
    public InputTranslatorPassThroughSingle() {
    }

    /**
     * Passes through the calculate change args.
     *
     * @param item The calculate change args to pass through.
     *
     * @return The passed through calculate change args.
     */
    @Override
    protected CalculateChangeArgs translateImpl(final CalculateChangeArgs item) {
        return item;
    }
}
