package com.example.cashregister.core.input;

import java.io.InputStream;

/**
 * Translates a class path resource name to an input stream, e.g.
 * {@code /com/example/cashregister/core/input/input_sets/successful_single_input.json}, so a test can run a whole
 * workflow on a sample input file that ships with the tests.
 * <p>
 * A test fixture, not part of the library: the applications' input comes from files, request bodies or values typed
 * in the REPL, never from a class path resource looked up by name. A plain class, made with {@code new}, since it holds
 * no state and needs no other component.
 */
public final class InputStreamTranslatorResourceName extends InputStreamTranslatorBase<String> {
    /**
     * Creates a translator; tests call it with {@code new}, as the class description says.
     */
    public InputStreamTranslatorResourceName() {
    }

    /**
     * Translates a resource name to an input stream.
     *
     * @param resourceName The resource name, absolute, e.g. {@code /cash_register.properties}.
     *
     * @return The input stream, or {@code null} when there is no such resource, which the parser then rejects.
     *
     * @throws NullPointerException When resourceName is null.
     */
    @Override
    protected InputStream translateImpl(final String resourceName) {
        return InputStreamTranslatorResourceName.class.getResourceAsStream(resourceName);
    }
}
