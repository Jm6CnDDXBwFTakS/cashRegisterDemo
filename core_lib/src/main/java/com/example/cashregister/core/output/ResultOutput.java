package com.example.cashregister.core.output;

import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.calc.ChangeCalculatorBase;
import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.money.UnitValue;
import com.example.cashregister.core.shared.exceptions.ErrorOutput;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import org.apache.commons.collections4.MultiSet;
import org.apache.commons.collections4.SortedMultiSet;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * One calculate change result as output data, the form the JSON output files, the REST answer, the REPL and the Tango
 * error details write it in. Plain values only: the amounts are already formatted in the output locale, so writing it
 * needs no locale and no custom serializer. Example, for en-US:
 * <pre>{@code
 * { "id" : "06a0cbf5-6910-4517-a319-a71ef6d7196e", "calculator" : "FEWEST",
 *   "owed" : "€3.00 (EUR)", "tendered" : "€5.50 (EUR)", "change" : "€2.50 (EUR)",
 *   "pieces" : [ { "name" : "two euro coin", "value" : "€2.00 (EUR)", "count" : 1 },
 *                { "name" : "50 euro cent coin", "value" : "€0.50 (EUR)", "count" : 1 } ],
 *   "errors" : [ ] }
 * }</pre>
 * <p>
 * Why the amounts are formatted here, with {@link CurrencyValue#toString(Locale)}, and not left to Jackson: Jackson
 * would write a {@link CurrencyValue} as an object of its getters,
 * e.g. {@code {"unitValue" : 435, "currency" : "USD"}}, not as a formatted amount; and a {@code ToStringSerializer}
 * would call the no-argument {@code toString()}, which formats in the JVM's default locale, not the output locale (see
 * {@code NoArgToStringCheck}).
 *
 * @param id Identifies the result, e.g. so a Tango error summary line can point at its error details.
 * @param calculator The name of the calculator that calculated it, e.g. {@code FEWEST}; see
 * {@link ChangeCalculatorBase#getName()}.
 * @param owed The owed amount; {@code null} when the owed or the tendered value could not be parsed (see
 * {@link #of(CalculateChangeResult, Locale)}).
 * @param tendered The tendered amount; {@code null} when the owed or the tendered value could not be parsed.
 * @param change The change; {@code null} when there is none, i.e. the calculation failed.
 * @param pieces The change as coins and notes, largest first; empty when there is none.
 * @param errors Why the calculation failed, each reason once; empty when it succeeded. Which exceptions are listed:
 * see {@link #of(CalculateChangeResult, Locale)}.
 */
@JsonPropertyOrder({"id", "calculator", "owed", "tendered", "change", "pieces", "errors"})
public record ResultOutput(
        UUID id,
        String calculator,
        String owed,
        String tendered,
        String change,
        List<PieceOutput> pieces,
        List<ErrorOutput> errors) {
    /**
     * Keeps unmodifiable copies of the lists, so an output, once made, cannot change.
     *
     * @param id See the record's Javadoc.
     * @param calculator See the record's Javadoc.
     * @param owed See the record's Javadoc.
     * @param tendered See the record's Javadoc.
     * @param change See the record's Javadoc.
     * @param pieces See the record's Javadoc.
     * @param errors See the record's Javadoc.
     */
    public ResultOutput {
        pieces = List.copyOf(pieces);
        errors = List.copyOf(errors);
    }

    /**
     * Describes one result, its amounts formatted in {@code outputLocale}.
     * <p>
     * An amount a parser could not read is written as {@code null}, not as the {@link CurrencyValue#INVALID}
     * placeholder that stands in for it, which would show a made-up amount such as
     * {@code -¤9,223,372,036,854,775,808 (XXX)} where the user typed e.g. {@code abc}. Why {@code null}, and not the
     * text the user typed: the args keep only parsed values, and the row's {@code errors} already say which value was
     * wrong. Example, for {@code {"owed": "abc", "tendered": "2.00"}}: {@code "owed" : null, "tendered" : null}.
     * <p>
     * Which exceptions become {@code errors}, each reason once and without the wrappers that only say "the args are
     * invalid": see {@code reasonsOf}, below.
     *
     * @param result The result.
     * @param outputLocale The locale to format the amounts in.
     *
     * @return The result's output.
     */
    static ResultOutput of(final CalculateChangeResult result, final Locale outputLocale) {
        final UUID id = result.getUuid();
        final String calculator = result.getCalculatorName();
        final CalculateChangeArgs args = result.getInputArgs();
        final CurrencyValue owedValue = args.getOwed();
        final String owed = formatOrNull(owedValue, outputLocale);
        final CurrencyValue tenderedValue = args.getTendered();
        final String tendered = formatOrNull(tenderedValue, outputLocale);
        final CurrencyValue changeValue = result.getOutputChangeValue();
        final String change = formatOrNull(changeValue, outputLocale);
        final SortedMultiSet<PhysicalCurrency> changeMultiSet = result.getOutputChangeMultiSet();
        /* entrySet() iterates in the multiset's own order, largest piece first, as the change is given */
        final List<PieceOutput> pieces = changeMultiSet.entrySet()
                .stream()
                .map((final MultiSet.Entry<PhysicalCurrency> entry) -> {
                    return PieceOutput.of(entry, outputLocale);
                })
                .toList()
                ;
        final List<Throwable> reasons = reasonsOf(result);
        final List<ErrorOutput> errors = ErrorOutput.listOf(reasons);
        return new ResultOutput(id, calculator, owed, tendered, change, pieces, errors);
    }

    /**
     * Gives the exceptions that explain why a result failed, so each reason is listed once, and only real reasons.
     * <p>
     * The concept: a result with invalid args holds each reason twice over. The args hold the reasons themselves;
     * {@link ChangeCalculatorBase} then puts in the result an {@code InvalidCalculateChangeArgsException}, which only
     * says the args are invalid, and its cause, a {@code CalculateCompoundException} holding those same reasons (the
     * compound exception has no cause of its own, so the result holds just these two). So:
     * <ul>
     *   <li>When the args hold reasons, those are the errors, and the result's own exceptions, the wrappers, are left
     *   out. {@link CalculateChangeArgs.IntentionallyInvalidArgsException} is left out too: it only marks args a
     *   parser could not build, and the reasons after it say why.</li>
     *   <li>Otherwise the result's own exceptions are, e.g. a {@code CalculateImplException} and its causes when a
     *   calculator failed on valid args; or none, when the calculation succeeded.</li>
     * </ul>
     * {@link ErrorOutput#listOf(java.util.Collection)} then expands any compound exception into its parts. Example:
     * owed 3.50 EUR, tendered 1.00 EUR gives one error, a {@code TenderedValueLessThanOwedValueException}, not that
     * plus the two wrappers. And a line {@code abc,2.00} gives the parser's reason only, not the marker.
     * <p>
     * Should args hold the marker alone, the result's own exceptions are listed, so a failed result never shows an
     * empty list.
     *
     * @param result The result.
     *
     * @return The exceptions to list, before compound exceptions are expanded.
     */
    private static List<Throwable> reasonsOf(final CalculateChangeResult result) {
        final CalculateChangeArgs args = result.getInputArgs();
        final List<Throwable> argsReasons = args.getInputArgsExceptionList()
                .stream()
                .filter((final Throwable reason) -> {
                    return ! (reason instanceof CalculateChangeArgs.IntentionallyInvalidArgsException);
                })
                .toList()
                ;
        if (argsReasons.isEmpty()) {
            return result.getOutputResultExceptionList();
        }
        return argsReasons;
    }

    /**
     * Formats an amount in the output locale; {@code null} for no amount, and for the {@link CurrencyValue#INVALID}
     * placeholder (see {@link #of(CalculateChangeResult, Locale)}). Compared by {@code equals}, not identity, so a copy
     * of the placeholder is caught too; no parsed value equals it, since its unit value, {@link UnitValue#INVALID}, is
     * negative, which the factories of {@link UnitValue} reject.
     *
     * @param currencyValue The amount, or {@code null}.
     * @param outputLocale The locale to format it in.
     *
     * @return The formatted amount, e.g. {@code €2.50 (EUR)} for en-US, or {@code null}.
     */
    private static String formatOrNull(final CurrencyValue currencyValue, final Locale outputLocale) {
        if (currencyValue == null || CurrencyValue.INVALID.equals(currencyValue)) {
            return null;
        }
        return currencyValue.toString(outputLocale);
    }
}
