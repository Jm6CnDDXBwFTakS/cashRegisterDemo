package com.example.cashregister.core.input;

import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.ExceptionList;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NonNull;
import lombok.Setter;

import java.util.Collections;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One row of input: what is owed and what is tendered, e.g. owed 4.35 USD, tendered 5.00 USD, plus the reasons the
 * row is invalid, if any.
 * <p>
 * Why the reasons live in the args rather than being thrown: one bad row of a batch must not stop the others, so
 * parsers and {@link CalculateChangeArgsValidator} record what is wrong here, and the row's result reports it.
 */
@Getter(AccessLevel.PUBLIC)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public final class CalculateChangeArgs {
    // Lombok copies a field's Javadoc to the getter and builder method it generates: the @param tag goes to the
    // builder method and the @return tag to the getter (the field itself keeps neither).
    /**
     * The currency value that is owed.
     *
     * @param owed The currency value that is owed.
     * @return The currency value that is owed.
     */
    @NonNull
    private final CurrencyValue owed;
    /**
     * The currency value that is tendered.
     *
     * @param tendered The currency value that is tendered.
     * @return The currency value that is tendered.
     */
    @NonNull
    private final CurrencyValue tendered;

    /**
     * The reasons these args are invalid, e.g. a parse or validation exception; empty when they are valid.
     */
    @Getter(AccessLevel.NONE)
    private final List<Throwable> inputArgsExceptionListInternal = new ExceptionList();
    /**
     * Whether validation of these args has started; set by {@link #tryBeginValidation()}, so that it runs only once,
     * and cleared again by {@link #rollbackValidation(int)} if it fails with an exception, so that a later call runs
     * it again (see {@link CalculateChangeArgsValidator#validate(CalculateChangeArgs)}). Kept private, so only those
     * two methods change it, always together with the reasons.
     */
    @Getter(AccessLevel.NONE)
    private final AtomicBoolean validationStarted = new AtomicBoolean(false);

    /**
     * The reasons these args are invalid, read-only; add one with {@link #addInputArgsException(Throwable)}.
     *
     * @return The reasons these args are invalid, read-only; empty when they are valid.
     */
    @Getter
    private final List<Throwable> inputArgsExceptionList =
            Collections.unmodifiableList(this.inputArgsExceptionListInternal);

    /**
     * Starts building calculate change args; e.g.
     * {@code CalculateChangeArgs.builder().owed(owed).tendered(tendered).build()}.
     * <p>
     * Written here, rather than left to Lombok's {@code @Builder}, only so it can carry this Javadoc; Lombok skips
     * generating a builder method that already exists.
     *
     * @return A new, empty builder.
     */
    public static CalculateChangeArgsBuilder builder() {
        return new CalculateChangeArgsBuilder();
    }

    /**
     * Creates args for a row a parser could not read, so the row still gets a result that says why. Example: for the
     * line {@code abc,2.00} a parser creates these and adds the reason, e.g. the parser's own exception whose cause is
     * the number parser's exception, with {@link #addInputArgsException(Throwable)}.
     * <p>
     * Owed and tendered are the {@link CurrencyValue#INVALID} placeholder; the first reason is always an
     * {@link IntentionallyInvalidArgsException}; and the args count as validated already, so the validator skips them.
     *
     * @return The invalid args.
     */
    public static CalculateChangeArgs createIntentionallyInvalidArgs() {
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(CurrencyValue.INVALID)
                .tendered(CurrencyValue.INVALID)
                .build()
                ;
        args.addInputArgsException(new IntentionallyInvalidArgsException());
        args.tryBeginValidation();
        return args;
    }

    /**
     * Adds an exception to these calculate change args, which makes them invalid; e.g. a parser adds the exception
     * that explains why an input line could not be parsed.
     *
     * @param throwable The exception to add.
     *
     * @see #createIntentionallyInvalidArgs()
     */
    public void addInputArgsException(final Throwable throwable) {
        this.inputArgsExceptionListInternal.add(throwable);
    }

    /**
     * Marks these args as being validated, unless that has started already; the validator calls it first, so it runs
     * its checks only once per args. Example: {@code if (args.tryBeginValidation()) { ...checks... }}.
     *
     * @return {@code true} when this call started validation, so the caller runs the checks; {@code false} when it had
     * started already.
     *
     * @see CalculateChangeArgsValidator#validate(CalculateChangeArgs)
     */
    boolean tryBeginValidation() {
        return this.validationStarted.compareAndSet(false, true);
    }

    /**
     * Undoes a validation attempt that failed part way: removes the reasons added at or after {@code reasonsBefore},
     * keeping those added before it, e.g. a parser's, and marks these args as not validated, so a later call runs
     * every check again.
     *
     * @param reasonsBefore The size of {@link #inputArgsExceptionList} before the attempt began.
     *
     * @see CalculateChangeArgsValidator#validate(CalculateChangeArgs)
     */
    void rollbackValidation(final int reasonsBefore) {
        final int size = this.inputArgsExceptionListInternal.size();
        this.inputArgsExceptionListInternal.subList(reasonsBefore, size).clear();
        this.validationStarted.set(false);
    }

    /**
     * Whether these args are valid: validated, with no reason recorded.
     * <p>
     * This only reads the result: the arguments must have been validated already, by the
     * {@link CalculateChangeArgsValidator} of the caller's own Spring context (e.g. {@code ChangeCalculatorBase}
     * validates before it asks). Why it does not validate itself: these arguments are not a Spring bean, so it would
     * have to find a validator statically, and the validator holds settings such as the maximum tendered value, which
     * belong to one context.
     *
     * @return {@code true} when these args are valid; otherwise, {@code false}.
     *
     * @throws IsValidNotValidatedException When these arguments have not been validated yet.
     * @see #inputArgsExceptionList
     */
    public boolean isValid() {
        if (! this.validationStarted.get()) {
            throw new IsValidNotValidatedException();
        }
        return this.getInputArgsExceptionList().isEmpty();
    }

    /**
     * The JSON input format that {@link JsonInputParser} reads; see there for an example.
     */
    @Getter(AccessLevel.PACKAGE)
    @Setter(AccessLevel.PACKAGE)
    @JsonPropertyOrder({"currency", "inputLocale", "owedAndTenderedList"})
    static final class InputModel {
        /**
         * The ISO 4217 code of the currency for the calculate change args, e.g. {@code "USD"}; optional, when missing
         * (or {@code null}) the configured {@link CashRegisterProperties#getCurrency()} is used, as for text input.
         * <p>
         * Why text, not a {@link Currency}: Jackson's own conversion reads an empty code as missing, so
         * {@code "currency" : ""} would quietly use the configured currency; as text, {@link JsonInputParser} checks
         * it, and rejects a blank code as it does an unknown one.
         */
        @JsonProperty
        private String currency;
        /**
         * The IETF BCP 47 language tag of the input locale used to parse the owed and tendered values, e.g.
         * {@code "de-DE"}; optional, when missing (or {@code null}) the configured
         * {@link CashRegisterProperties#getInputLocale()} is used, as for text input.
         * <p>
         * Why text, not a {@link Locale}: Jackson's own conversion is lenient, e.g. it reads {@code "de_DE"}, which is
         * not a language tag, as de-DE, and {@code ""} as the root locale; as text, {@link JsonInputParser} checks it
         * the same way as the configured locales and the REST API's {@code outputLocale}.
         */
        @JsonProperty
        private String inputLocale;
        /**
         * The rows; each becomes one calculate change args.
         */
        @JsonProperty
        private List<OwedAndTendered> owedAndTenderedList;

        /**
         * One row of the input model. The values are text, so each is parsed in the input locale, e.g.
         * {@code "1.234,56"} in {@code de-DE}.
         */
        @Getter(AccessLevel.PACKAGE)
        @Setter(AccessLevel.PACKAGE)
        @JsonPropertyOrder({"owed", "tendered"})
        static class OwedAndTendered {
            /**
             * The owed value, as typed, e.g. {@code "4.35"}.
             */
            @JsonProperty
            private String owed;
            /**
             * The tendered value, as typed, e.g. {@code "5.00"}.
             */
            @JsonProperty
            private String tendered;
        }
    }

    /**
     * Thrown by {@link #isValid()} when the args have not been validated yet.
     */
    static final class IsValidNotValidatedException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        IsValidNotValidatedException() {
            super("calculate change args must be validated before isValid() is asked");
        }
    }

    /**
     * Recorded first by {@link #createIntentionallyInvalidArgs()}: marks args that a parser could not build, e.g. from
     * the line {@code abc,2.00}; the reasons after it say why.
     * <p>
     * Not an {@link InvalidInputExceptionBase} itself: the parse may have failed for a reason that is not the user's
     * fault, so the reasons next to it decide; see {@code ChangeCalculatorBase.InvalidCalculateChangeArgsException}.
     * For the same reason, it is a marker rather than a reason, and the JSON output leaves it out of a row's
     * {@code errors}; see {@code ResultOutput}.
     */
    public static final class IntentionallyInvalidArgsException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        IntentionallyInvalidArgsException() {
            super("these calculate change args are intentionally invalid");
        }
    }

    /**
     * Builds {@link CalculateChangeArgs}; Lombok's {@code @Builder} generates the field-setting methods
     * ({@code owed(...)}, {@code tendered(...)}) into this class.
     * <p>
     * Declared here, rather than left entirely to Lombok, only so the class and its {@link #build()} method can carry
     * Javadoc; Lombok fills in whatever a declared builder class leaves out.
     */
    public static class CalculateChangeArgsBuilder {
        /**
         * Creates an empty builder; use {@link CalculateChangeArgs#builder()}.
         */
        CalculateChangeArgsBuilder() {
        }

        /**
         * Builds the calculate change args from the values set on this builder.
         *
         * @return The new calculate change args.
         *
         * @throws NullPointerException When {@code owed} or {@code tendered} was not set (both are {@code @NonNull}).
         */
        public CalculateChangeArgs build() {
            return new CalculateChangeArgs(this.owed, this.tendered);
        }
    }
}
