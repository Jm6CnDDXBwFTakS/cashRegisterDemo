package com.example.cashregister.core.input;

import java.io.InputStream;

/**
 * The base of the translators that open an {@code InputStream} for an {@link InputStreamParserBase}, e.g. from a file
 * name, a {@link java.nio.file.Path} or a class path resource name.
 *
 * @param <TInput> The type of input, e.g. {@code String} for a file name.
 */
public abstract class InputStreamTranslatorBase<TInput> extends InputTranslatorBase<TInput, InputStream> {
    /**
     * Creates the base part of a subclass; only subclasses call it.
     */
    protected InputStreamTranslatorBase() {
    }
}
