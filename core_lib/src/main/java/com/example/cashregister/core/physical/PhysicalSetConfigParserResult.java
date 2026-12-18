package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.money.UnitValue;
import com.example.cashregister.core.shared.collect.MultimapUtils;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.ExceptionList;
import com.google.common.base.Function;
import com.google.common.collect.Multimap;
import com.google.common.collect.Multimaps;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.text.TextStringBuilder;

import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The result of reading one physical set file: the {@link PhysicalSetConfig}, or why it could not be loaded, plus
 * the problems found in its data, e.g. two pieces with the same value.
 * <p>
 * Why a result rather than an exception: every file's problems are collected and reported together at startup (see
 * {@link PhysicalSetConfigParser}). Once all are valid,
 * {@link PhysicalSetConfigParserResultCollection#toPhysicalSets()} turns them into the sets of the
 * {@link PhysicalSetMap}.
 * <p>
 * Two kinds of failure, named for when they happen: a load failure ({@link #getLoadException()}) means there is no
 * usable config, e.g. the file is not JSON; data validation failures ({@link #getDataValidationExceptionList()})
 * are problems in a config that did load, e.g. two pieces with the same value.
 */
@Getter(AccessLevel.PACKAGE)
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class PhysicalSetConfigParserResult {
    /**
     * The problems found in the data of a config that was loaded, e.g. a zero unit value; empty when there are none.
     */
    private final List<Throwable> dataValidationExceptionList = new ExceptionList();
    /**
     * The config read from the file, or {@code null} when none was.
     */
    @Getter(AccessLevel.NONE)
    private PhysicalSetConfig physicalSetConfig = null;
    /**
     * Why the set could not be loaded, or {@code null} when it was: the resource could not be opened, read or closed,
     * its JSON could not be parsed into a {@link PhysicalSetConfig}, or the config is incomplete.
     */
    private Throwable loadException = null;
    /**
     * Where the config was read from, e.g. {@code class path resource [.../physical_sets/USD.json]}, so a failure
     * that involves several results, e.g. two files for the same currency, can name the files; {@code null} when the
     * config did not come from a resource, e.g. in a test.
     */
    private String source = null;

    /**
     * Creates the result for a file that could not be loaded.
     *
     * @param loadException Why, e.g. the file is not JSON.
     *
     * @return The result.
     */
    static PhysicalSetConfigParserResult fromLoadException(final Throwable loadException) {
        final PhysicalSetConfigParserResult result = new PhysicalSetConfigParserResult();
        result.loadException = loadException;
        return result;
    }

    /**
     * Creates the result for a config that was read, and checks its data.
     *
     * @param physicalSetConfig The config.
     * @param source Where the config was read from, e.g. the resource's description; see {@link #getSource()}.
     *
     * @return The result.
     */
    static PhysicalSetConfigParserResult fromPhysicalSetConfig(
            final PhysicalSetConfig physicalSetConfig,
            final String source) {
        final PhysicalSetConfigParserResult result = new PhysicalSetConfigParserResult();
        result.physicalSetConfig = physicalSetConfig;
        result.source = source;
        result.doDataValidation();
        return result;
    }

    /**
     * Checks whether the config was loaded: read, parsed and complete, i.e. it names a currency and has pieces.
     * <p>
     * Why the parts are checked again: {@link PhysicalSetConfigParser} turns an incomplete config into a load
     * exception before it makes a result, so for its results only the first test can fail; but a result made another
     * way, e.g. {@code fromPhysicalSetConfig(null, null)} in a test, would otherwise fail later, in the data
     * validation, with a {@link NullPointerException} instead of being reported as not loaded.
     *
     * @return {@code true} when the config was loaded; otherwise, {@code false}.
     */
    boolean isLoaded() {
        if (this.loadException != null || this.physicalSetConfig == null) {
            return false;
        }
        final List<UnitValueAndName> pieces = this.physicalSetConfig.getPieces();
        return this.physicalSetConfig.getCurrency() != null && pieces != null && ! pieces.isEmpty();
    }

    /**
     * Checks for full success: the config was read, and its data passed every check, e.g. no duplicate pieces. A
     * config that was not read fails this too, since there is no data to check.
     *
     * @return {@code true} when the config was read and its data is valid; otherwise, {@code false}.
     */
    boolean isDataValidationSuccessful() {
        return this.isLoaded() && this.getDataValidationExceptionList().isEmpty();
    }

    /**
     * The config, if one was read.
     *
     * @return The config, or empty.
     */
    private Optional<PhysicalSetConfig> findPhysicalSetConfig() {
        return Optional.ofNullable(this.physicalSetConfig);
    }

    /**
     * The config, for a caller that knows one was read.
     *
     * @return The config.
     *
     * @throws QueryPhysicalSetConfigNotPresentException When no config was read.
     */
    PhysicalSetConfig queryPhysicalSetConfig() {
        return this.findPhysicalSetConfig()
                .orElseThrow(QueryPhysicalSetConfigNotPresentException::new)
                ;
    }

    /**
     * The config's currency, if a config was read and names one.
     *
     * @return The currency, or empty.
     */
    private Optional<Currency> findCurrency() {
        return this.findPhysicalSetConfig()
                .map(PhysicalSetConfig::getCurrency)
                ;
    }

    /**
     * The config's currency, for a caller that knows there is one.
     *
     * @return The currency.
     *
     * @throws QueryCurrencyNotPresentException When no config was read, or it names no currency.
     */
    Currency queryCurrency() {
        return this.findCurrency()
                .orElseThrow(QueryCurrencyNotPresentException::new)
                ;
    }

    /**
     * Checks the data of a loaded config, recording each problem: a unit value that is not positive, two pieces with
     * the same unit value, or a unit value that is not a multiple of the smallest.
     *
     * @see #checkDuplicateUnitValues()
     * @see #checkAllUnitValuesMustBePositive()
     * @see #checkAllUnitValuesMustBeMultiplesOfSmallest()
     */
    private void doDataValidation() {
        if (! this.isLoaded()) {
            return;
        }
        this.checkAllUnitValuesMustBePositive();
        this.checkDuplicateUnitValues();
        this.checkAllUnitValuesMustBeMultiplesOfSmallest();
    }

    /**
     * Records an {@link AllUnitValuesMustBePositiveException} when any unit value is zero, e.g. a
     * {@code "unitValue": 0} typo. A negative unit value never gets here: no negative {@link UnitValue} can be made,
     * so such a file fails to load (see {@link UnitValue#valueOf(java.math.BigInteger)}).
     */
    private void checkAllUnitValuesMustBePositive() {
        final List<UnitValueAndName> pieces = this.queryPhysicalSetConfig().getPieces();
        final List<UnitValueAndName> nonPositiveUnitValues = pieces
                .stream()
                .filter(this::isUnitValueNonPositive)
                .collect(Collectors.toList())
                ;
        if (! nonPositiveUnitValues.isEmpty()) {
            final String message = new TextStringBuilder()
                    .appendln("all unit values must be positive")
                    .appendln(nonPositiveUnitValues)
                    .get();
            final Throwable throwable = new AllUnitValuesMustBePositiveException(message);
            this.dataValidationExceptionList.add(throwable);
        }
    }

    /**
     * Records a {@link DuplicateUnitValueException} when two pieces have the same unit value, e.g. a "penny" and a
     * "cent" both worth 1; pieces are identified by value (see {@link PhysicalCurrency}).
     */
    private void checkDuplicateUnitValues() {
        final Multimap<UnitValue, UnitValueAndName> groupedByUnitValue = this.groupByUnitValue();
        final Multimap<UnitValue, UnitValueAndName> duplicateUnitValues =
                MultimapUtils.filterKeysWithMoreThanOneValue(groupedByUnitValue);
        if (! duplicateUnitValues.isEmpty()) {
            final String message = new TextStringBuilder()
                    .appendln("duplicate unit value(s) found")
                    .appendln(duplicateUnitValues)
                    .get();
            final Throwable throwable = new DuplicateUnitValueException(message);
            this.dataValidationExceptionList.add(throwable);
        }
    }

    /**
     * Records an {@link AllUnitValuesMustBeMultiplesOfSmallestException} when a unit value is not a multiple of the
     * smallest.
     * <p>
     * Why: the converters work from the largest piece of physical currency down to the smallest, and a value can only
     * be converted when it is divisible by the smallest piece (see {@link PhysicalSetMap#checkRepresentation}). When
     * every piece is a multiple of the smallest piece, whatever is left after taking any piece is still a multiple of
     * the smallest piece, so the smallest piece always finishes the job exactly. Without this rule, taking a piece can
     * leave a remainder smaller than every remaining piece. E.g. the made-up set {5, 2} (no real currency; it is the
     * {@code not_multiple_of_smallest} test fixture): 6 can be made as 2 + 2 + 2, but taking the 5 first leaves 1,
     * which no piece can make, so {@link PhysicalConverterRandom}, which takes pieces at random, would fail such a row
     * about half of the time.
     * <p>
     * Such sets are rare in real currencies, and the converters and the fewest pieces tables (see {@link PieceUnits})
     * all rely on this rule, so such sets are rejected at load instead of supported. This check lists every piece that
     * is not a multiple, reported together with the other problems of every set file; without it, startup would still
     * fail, but only on the first such piece, when {@link FewestPieces#create(java.util.SortedSet)} counts the set's
     * pieces in units ({@link PieceUnits#create(java.util.SortedSet)}).
     * <p>
     * Examples: USD (1, 5, 10, 25, ...) and FJD (5, 10, 20, 50, ...; its smallest coin is 5 cents) are valid; the
     * made-up {5, 2} is not.
     * <p>
     * This check is skipped when any unit value is non-positive, since there is no meaningful smallest value then, and
     * {@link #checkAllUnitValuesMustBePositive()} already reports it.
     */
    private void checkAllUnitValuesMustBeMultiplesOfSmallest() {
        final List<UnitValueAndName> pieces = this.queryPhysicalSetConfig().getPieces();
        final boolean anyNonPositive = pieces
                .stream()
                .anyMatch(this::isUnitValueNonPositive)
                ;
        if (anyNonPositive) {
            return;
        }

        final UnitValue smallest = pieces
                .stream()
                .map(UnitValueAndName::getUnitValue)
                .min(UnitValue::compareTo)
                .orElseThrow()
                ;
        final List<UnitValueAndName> notMultiples = pieces
                .stream()
                .filter((final UnitValueAndName unitValueAndName) -> {
                    return ! unitValueAndName.getUnitValue().isMultipleOf(smallest);
                })
                .collect(Collectors.toList())
                ;
        if (! notMultiples.isEmpty()) {
            final String message = new TextStringBuilder()
                    .appendln("all unit values must be multiples of the smallest unit value")
                    .append(" smallest unit value => ").appendln(smallest)
                    .append(" not multiples => ").appendln(notMultiples)
                    .get();
            final Throwable throwable = new AllUnitValuesMustBeMultiplesOfSmallestException(message);
            this.dataValidationExceptionList.add(throwable);
        }
    }

    /**
     * Groups the pieces by unit value, so a duplicate value shows as a key with more than one piece.
     *
     * @return A {@link Multimap} keyed on unit values, mapping to unit value and name objects.
     *
     * @see Multimaps#index(Iterable, Function)
     */
    private Multimap<UnitValue, UnitValueAndName> groupByUnitValue() {
        final List<UnitValueAndName> unitValueAndNameList = this.queryPhysicalSetConfig().getPieces();
        final Multimap<UnitValue, UnitValueAndName> groupedByUnitValue =
                Multimaps.index(unitValueAndNameList, UnitValueAndName::getUnitValue);
        return groupedByUnitValue;
    }

    /**
     * Whether a piece's unit value is zero or below; only zero can occur, see
     * {@link #checkAllUnitValuesMustBePositive()}.
     *
     * @param unitValueAndName The {@link UnitValueAndName} to check.
     *
     * @return {@code true} when the unit value is non-positive; otherwise, {@code false}.
     */
    private boolean isUnitValueNonPositive(final UnitValueAndName unitValueAndName) {
        return unitValueAndName.isNonPositive();
    }

    /**
     * Thrown by {@link #queryPhysicalSetConfig()} when no config was read.
     */
    static final class QueryPhysicalSetConfigNotPresentException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        QueryPhysicalSetConfigNotPresentException() {
            super("physical set config not present");
        }
    }

    /**
     * Thrown by {@link #queryCurrency()} when no config was read, or it names no currency.
     */
    static final class QueryCurrencyNotPresentException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        QueryCurrencyNotPresentException() {
            super("currency not present");
        }
    }

    /**
     * Recorded by {@link #checkAllUnitValuesMustBePositive()} when a unit value is zero.
     */
    static final class AllUnitValuesMustBePositiveException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        AllUnitValuesMustBePositiveException(final String message) {
            super(message);
        }
    }

    /**
     * Recorded by {@link #checkDuplicateUnitValues()} when two pieces have the same unit value.
     */
    static final class DuplicateUnitValueException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        DuplicateUnitValueException(final String message) {
            super(message);
        }
    }

    /**
     * Recorded by {@link #checkAllUnitValuesMustBeMultiplesOfSmallest()} when a unit value is not a multiple of the
     * smallest, e.g. the set {5, 2}.
     */
    static final class AllUnitValuesMustBeMultiplesOfSmallestException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        AllUnitValuesMustBeMultiplesOfSmallestException(final String message) {
            super(message);
        }
    }
}
