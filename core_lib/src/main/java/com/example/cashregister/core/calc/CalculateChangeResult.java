package com.example.cashregister.core.calc;

import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import lombok.Getter;
import org.apache.commons.collections4.MultiSet;
import org.apache.commons.collections4.MultiSetUtils;
import org.apache.commons.collections4.SortedMultiSet;
import org.apache.commons.collections4.multiset.TreeMultiSet;
import org.apache.commons.collections4.multiset.UnmodifiableSortedMultiSet;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * The outcome of one owed and tendered pair: either the change, e.g. 0.65 USD as two quarters, a dime and a nickel, or
 * the exceptions that explain why there is none, e.g. a tendered value less than the owed value. A failure is a
 * result rather than a thrown exception, so one bad row does not stop the other rows of a file.
 */
@Getter
public final class CalculateChangeResult {
    // Lombok copies a field's Javadoc to the getter it generates, with the @return tag (the field keeps none of it).
    /**
     * A random identifier for this result, written as the {@code id} of its output, so a row of the output can be
     * matched to the result it came from, e.g. in a log.
     *
     * @return The identifier, e.g. {@code ab34da15-...}.
     */
    @Getter
    private final UUID uuid = UUID.randomUUID();
    /**
     * The calculate change args which produced this result.
     *
     * @return The calculate change args which produced this result.
     */
    private CalculateChangeArgs inputArgs;
    /**
     * The value of the change; {@code null} when the calculation failed.
     *
     * @return The value of the change, e.g. 0.65 USD; {@code null} when the calculation failed.
     */
    private CurrencyValue outputChangeValue = null;
    /**
     * The change; empty when the calculation failed. Unmodifiable, so it is handed out as is.
     */
    private SortedMultiSet<PhysicalCurrency> outputChangeMultiSet = MultiSetUtils.emptySortedMultiSet();
    /**
     * The exceptions that explain why the calculation failed; empty when it succeeded. Unmodifiable, so it is handed
     * out as is.
     */
    private List<Throwable> outputResultExceptionList = Collections.emptyList();
    /**
     * The name of the calculator which calculated this result, e.g. {@code FEWEST}; see
     * {@link ChangeCalculatorBase#getName()}.
     *
     * @return The name of the calculator, e.g. {@code FEWEST}.
     */
    private String calculatorName;

    /**
     * Private constructor; see {@link #successful(CalculateChangeArgs, CurrencyValue, String, Collection)} and
     * {@code unsuccessful(...)}, which create an empty result and fill it in.
     */
    private CalculateChangeResult() {
    }

    /**
     * Creates the result of a calculation that succeeded.
     *
     * @param inputArgs The input used to calculate the result.
     * @param outputChangeValue The change value to put in the result.
     * @param calculatorName The name of the change calculator used, e.g. {@code FEWEST}.
     * @param changeCollection The change collection to put in the result.
     *
     * @return The result.
     */
    public static CalculateChangeResult successful(
            final CalculateChangeArgs inputArgs,
            final CurrencyValue outputChangeValue,
            final String calculatorName,
            final Collection<PhysicalCurrency> changeCollection) {
        final CalculateChangeResult result = new CalculateChangeResult();
        final TreeMultiSet<PhysicalCurrency> changeMultiSet = copyOf(changeCollection);

        result.outputChangeValue = outputChangeValue;
        result.calculatorName = calculatorName;
        result.outputChangeMultiSet = UnmodifiableSortedMultiSet.unmodifiableSortedMultiSet(changeMultiSet);
        result.inputArgs = inputArgs;
        return result;
    }

    /**
     * Copies the change into a new sorted multiset, for {@link #successful}.
     * <p>
     * Why a multiset is copied entry by entry: {@code new TreeMultiSet<>(collection)} adds the pieces one at a time,
     * and iterating a multiset visits every piece, so the copy takes as long as the number of pieces, not the number
     * of kinds of piece. E.g. the most pieces for change of $99,999.99 (USD) is one entry, penny x 9,999,999, which
     * takes about 100 ms to copy piece by piece and microseconds by entry; a file of such rows would take minutes.
     * <p>
     * Any other collection, e.g. a {@link List} of pieces, is copied piece by piece, since it holds each piece
     * separately anyway.
     *
     * @param changeCollection The change.
     *
     * @return A new multiset holding the same pieces, with the same counts.
     */
    private static TreeMultiSet<PhysicalCurrency> copyOf(final Collection<PhysicalCurrency> changeCollection) {
        final TreeMultiSet<PhysicalCurrency> copy = new TreeMultiSet<>();
        if (changeCollection instanceof final MultiSet<PhysicalCurrency> changeMultiSet) {
            for (final MultiSet.Entry<PhysicalCurrency> entry : changeMultiSet.entrySet()) {
                copy.add(entry.getElement(), entry.getCount());
            }
            return copy;
        }
        copy.addAll(changeCollection);
        return copy;
    }

    /**
     * Creates the result of a calculation that failed.
     *
     * @param inputArgs The input used to calculate the result.
     * @param calculatorName The name of the change calculator used, e.g. {@code FEWEST}.
     * @param throwableCollection The exceptions that explain the failure.
     *
     * @return The result.
     */
    static CalculateChangeResult unsuccessful(
            final CalculateChangeArgs inputArgs,
            final String calculatorName,
            final Collection<Throwable> throwableCollection) {
        final CalculateChangeResult result = new CalculateChangeResult();

        result.calculatorName = calculatorName;
        result.outputResultExceptionList = List.copyOf(throwableCollection);
        result.inputArgs = inputArgs;
        return result;
    }

    /**
     * The change; empty when the calculation failed.
     *
     * @return The change, as an unmodifiable multiset.
     */
    public SortedMultiSet<PhysicalCurrency> getOutputChangeMultiSet() {
        return this.outputChangeMultiSet;
    }

    /**
     * Whether the calculation succeeded, i.e. there are no exceptions.
     *
     * @return {@code true} when there are no exceptions.
     */
    public boolean isSuccessful() {
        return this.getOutputResultExceptionList().isEmpty();
    }

    /**
     * The opposite of {@link #isSuccessful()}, e.g. for {@code filter(CalculateChangeResult::isNotSuccessful)}.
     *
     * @return {@code true} when there are exceptions.
     */
    public boolean isNotSuccessful() {
        return ! this.isSuccessful();
    }

    /**
     * The exceptions that explain why the calculation failed; empty when it succeeded.
     *
     * @return The exceptions, as an unmodifiable list.
     */
    public List<Throwable> getOutputResultExceptionList() {
        return this.outputResultExceptionList;
    }
}
