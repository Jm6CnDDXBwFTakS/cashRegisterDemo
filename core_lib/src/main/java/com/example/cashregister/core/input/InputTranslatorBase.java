package com.example.cashregister.core.input;


/**
 * The base of the input translators, the first step of the workflow: each turns what the user named into what a
 * parser reads. Example: {@link InputStreamTranslatorFilename} turns {@code "input.json"} into an open
 * {@code InputStream} for {@link JsonInputParser}. Keeping this apart from parsing lets one parser read a file, a
 * resource or a request body alike.
 *
 * @param <TInput> The type of input, e.g. {@code String} for a file name.
 * @param <TTranslation> The type a parser reads, e.g. {@code InputStream}.
 *
 */
public abstract class InputTranslatorBase<TInput, TTranslation> {
    /**
     * Creates the base part of a subclass; only subclasses call it.
     */
    protected InputTranslatorBase() {
    }

    /**
     * Translates the input for a parser, e.g. a file name into an open stream; subclasses implement
     * {@link #translateImpl(Object)}.
     *
     * @param input The input to translate.
     *
     * @return The translation.
     */
    public final TTranslation translate(final TInput input) {
        return this.translateImpl(input);
    }

    /**
     * Translates the input for a parser; see the class description.
     *
     * @param input The input to translate.
     *
     * @return The translation.
     */
    protected abstract TTranslation translateImpl(final TInput input);
}
