package com.example.cashregister.core.input;

import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

/**
 * The base of the input parsers, which turn an input into calculate change args, one per row. Example:
 * {@link JsonInputParser} reads {@code {"owedAndTenderedList": [{"owed": "4.35", "tendered": "5.00"}]}} from a stream
 * into one args, owed 4.35 and tendered 5.00 in the configured currency.
 * <p>
 * The base validates every args before returning them (see {@link CalculateChangeArgsValidator}), so a subclass only
 * parses, in {@link #parseImpl(Object)}. A row that cannot be parsed should become
 * {@link CalculateChangeArgs#createIntentionallyInvalidArgs()} rather than fail the whole input.
 *
 * @param <TInput> The input type, e.g. {@code InputStream}.
 */
public abstract class InputParserBase<TInput> {
    /**
     * Validates each args this parser makes, before they are returned; see {@link CalculateChangeArgsValidator}.
     * Why a field, set by Spring after construction, and not a constructor parameter: every subclass, in this module
     * and others, would then have to take it and pass it on, though only this class uses it.
     */
    @Autowired
    private CalculateChangeArgsValidator validator;

    /**
     * Creates the base part of a subclass; only subclasses call it.
     */
    protected InputParserBase() {
    }

    /**
     * Parses the input into calculate change args and validates each.
     *
     * @param input The input to parse.
     *
     * @return The args, one per row, in input order.
     */
    public final List<CalculateChangeArgs> parse(final TInput input) {
        final TInput limitedInput = this.limit(input);
        final List<CalculateChangeArgs> calculateChangeArgsList = this.parseImpl(limitedInput);
        this.validator.validate(calculateChangeArgsList);
        return calculateChangeArgsList;
    }

    /**
     * Lets a subclass limit how much input {@link #parseImpl(Object)} can read, e.g. by wrapping a stream, before
     * parsing starts. Returns the input unchanged by default.
     *
     * @param input The input; may be null, which must be passed on so that {@link #parseImpl(Object)} can report it.
     *
     * @return The input to parse.
     *
     * @see InputStreamParserBase#limit(InputStream)
     */
    protected TInput limit(final TInput input) {
        return input;
    }

    /**
     * Parses the input; the base validates the result.
     *
     * @param input The input, as {@link #limit(Object)} returned it.
     *
     * @return The args, one per row, in input order.
     */
    protected abstract List<CalculateChangeArgs> parseImpl(final TInput input);
}
