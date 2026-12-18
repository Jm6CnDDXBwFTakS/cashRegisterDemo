package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.shared.collect.MultimapUtils;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.CompoundExceptionBase;
import com.example.cashregister.core.shared.exceptions.ExceptionList;
import com.google.common.collect.Multimap;
import com.google.common.collect.Multimaps;
import com.google.common.collect.SortedSetMultimap;
import com.google.common.collect.TreeMultimap;
import org.apache.commons.text.TextStringBuilder;

import java.util.AbstractCollection;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Currency;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * The results of reading every physical set file, read-only: it checks them together, e.g. that no two files are for
 * the same currency ({@link #validateOnce()}), and turns them into the sets of the {@link PhysicalSetMap}
 * ({@link #toPhysicalSets()}).
 * <p>
 * Why {@link AbstractCollection}: it only needs {@link #iterator()} and {@link #size()}, and it is read-only by
 * default ({@code add} throws {@link UnsupportedOperationException}). It is also not {@link java.io.Serializable}; this
 * collection lives only while the physical set files are read at startup, and its results are not serializable, so it
 * should not claim to be, as e.g. Commons Collections' serializable {@code AbstractCollectionDecorator} would.
 */
final class PhysicalSetConfigParserResultCollection extends AbstractCollection<PhysicalSetConfigParserResult> {
    /**
     * Orders the currencies of {@link #toPhysicalSets()} by currency code, e.g. EUR before USD; {@link Currency} has
     * no natural order of its own.
     */
    static final Comparator<Currency> CURRENCY_CODE_ORDER = Comparator.comparing(Currency::getCurrencyCode);
    /**
     * The results in this collection.
     */
    private final Collection<PhysicalSetConfigParserResult> results = new ArrayList<>();
    /**
     * An unmodifiable view of {@link #results}, which {@link #iterator()} iterates, so its {@code remove} fails too.
     */
    private final Collection<PhysicalSetConfigParserResult> resultsUnmodifiable =
            Collections.unmodifiableCollection(this.results);
    /**
     * The results whose config was loaded (see {@link PhysicalSetConfigParserResult#isLoaded()}).
     */
    private final Collection<PhysicalSetConfigParserResult> loadedResults;
    /**
     * Whether {@link #validateOnce()} has started; set when it starts, so that it runs only once, and cleared again if
     * it fails, so that a later call runs it again.
     */
    private final AtomicBoolean validationStarted = new AtomicBoolean(false);

    /**
     * Creates the collection from the results, one per file.
     *
     * @param collection The results, e.g. one for {@code USD.json} and one for {@code TJS.json}.
     */
    PhysicalSetConfigParserResultCollection(final Collection<PhysicalSetConfigParserResult> collection) {
        this.results.addAll(collection);
        this.loadedResults = this.results
                .stream()
                .filter(PhysicalSetConfigParserResult::isLoaded)
                .collect(Collectors.toUnmodifiableList())
                ;
    }

    /**
     * Validates this collection, once: every file must have loaded with valid data, and no two files may be for the
     * same currency. A collection already validated is not checked again.
     * <p>
     * Every problem is reported at once, in one {@link ValidateOnceCompoundException}: the load exceptions of the
     * results, then their data validation exceptions, then a {@link DuplicateCurrencyException} for each currency that
     * more than one file is for. E.g. a broken {@code EUR.json} and two {@code USD} files give two exceptions, EUR's
     * load exception and one duplicate for USD, so one startup shows every broken file, not just the first.
     * <p>
     * When validation fails, the collection is marked as not validated again, so a later call checks it again and
     * fails again, rather than passing it.
     *
     * @throws ValidateOnceCompoundException When validation fails; it holds every load, data validation and duplicate
     * currency exception found.
     * @see #findDuplicateCurrencyExceptions()
     */
    void validateOnce() {
        if (this.validationStarted.compareAndSet(false, true)) {
            try {
                final List<Throwable> duplicateCurrencyExceptions = this.findDuplicateCurrencyExceptions();
                if (this.hasFailedResult() || ! duplicateCurrencyExceptions.isEmpty()) {
                    final List<Throwable> exceptionList = new ExceptionList();
                    exceptionList.addAll(this.collectValidationExceptions());
                    exceptionList.addAll(duplicateCurrencyExceptions);
                    throw new ValidateOnceCompoundException(exceptionList);
                }
            }
            catch (final RuntimeException exception) {
                /* not validated after all: undo, so a later call runs every check again */
                this.validationStarted.set(false);
                throw exception;
            }
        }
    }

    /**
     * Turns the loaded configurations into a sorted multimap of currency to its coins and notes, e.g. USD to the
     * penny, nickel, ..., and one hundred-dollar bill.
     *
     * @return An unmodifiable multimap, its currencies sorted by currency code ({@link #CURRENCY_CODE_ORDER}) and each
     * one's pieces in their natural order.
     *
     * @throws PhysicalSetConfigParserResult.QueryPhysicalSetConfigNotPresentException When a configuration is not
     * loaded; {@link #validateOnce()} rejects such a collection first.
     */
    SortedSetMultimap<Currency, PhysicalCurrency> toPhysicalSets() {
        final SortedSetMultimap<Currency, PhysicalCurrency> physicalSets =
                TreeMultimap.create(CURRENCY_CODE_ORDER, PhysicalCurrency::compareTo);
        for (final PhysicalSetConfigParserResult result : this.results) {
            final PhysicalSetConfig physicalSetConfig = result.queryPhysicalSetConfig();
            final Currency currency = physicalSetConfig.getCurrency();
            for (final UnitValueAndName piece : physicalSetConfig.getPieces()) {
                final PhysicalCurrency physicalCurrency = toPhysicalCurrency(currency, piece);
                physicalSets.put(currency, physicalCurrency);
            }
        }
        return Multimaps.unmodifiableSortedSetMultimap(physicalSets);
    }

    /**
     * Makes the physical currency of one configured piece, e.g. {@code quarter [$0.25 (USD)]} from the currency USD
     * and the piece named "quarter" with unit value 25.
     *
     * @param currency The currency of the piece.
     * @param piece The piece's name and unit value.
     *
     * @return The physical currency.
     */
    private static PhysicalCurrency toPhysicalCurrency(final Currency currency, final UnitValueAndName piece) {
        final CurrencyValue currencyValue = CurrencyValue.builder()
                .currency(currency)
                .unitValue(piece.getUnitValue())
                .build()
                ;
        return PhysicalCurrency.builder()
                .currencyValue(currencyValue)
                .name(piece.getName())
                .build()
                ;
    }

    /**
     * Collects every result's load exception, then every data validation exception.
     *
     * @return The exceptions; empty when every result is valid.
     */
    private Collection<Throwable> collectValidationExceptions() {
        final List<Throwable> loadExceptions = this.results
                .stream()
                .map(PhysicalSetConfigParserResult::getLoadException)
                .filter(Objects::nonNull)
                .collect(Collectors.toUnmodifiableList())
                ;
        final List<Throwable> dataValidationExceptions = this.results
                .stream()
                .map(PhysicalSetConfigParserResult::getDataValidationExceptionList)
                .flatMap(Collection::stream)
                .collect(Collectors.toUnmodifiableList())
                ;

        final ExceptionList exceptionList = new ExceptionList();
        exceptionList.addAll(loadExceptions);
        exceptionList.addAll(dataValidationExceptions);
        return exceptionList;
    }

    /**
     * Checks whether any set failed to load, i.e. was not read or has invalid data; see
     * {@link PhysicalSetConfigParserResult#isDataValidationSuccessful()}.
     *
     * @return {@code true} when at least one result in this collection failed; otherwise, {@code false}.
     */
    private boolean hasFailedResult() {
        return this.stream()
                .anyMatch((final PhysicalSetConfigParserResult result) -> {
                    return ! result.isDataValidationSuccessful();
                })
                ;
    }

    /**
     * Finds the currencies that more than one loaded result is for, one exception per currency, naming the files.
     *
     * @return A {@link DuplicateCurrencyException} for each duplicate currency, e.g. one whose message names both
     * {@code USD.json} and {@code USD_copy.json}; empty when there is none.
     */
    private List<Throwable> findDuplicateCurrencyExceptions() {
        /* only loaded results: a result that failed to load has no currency */
        final Multimap<Currency, PhysicalSetConfigParserResult> groupedByCurrency =
                Multimaps.index(this.loadedResults, PhysicalSetConfigParserResult::queryCurrency);
        final Multimap<Currency, PhysicalSetConfigParserResult> duplicateCurrency =
                MultimapUtils.filterKeysWithMoreThanOneValue(groupedByCurrency);
        final List<Throwable> exceptionList = new ArrayList<>();
        for (final Currency currency : duplicateCurrency.keySet()) {
            final List<String> sources = duplicateCurrency.get(currency)
                    .stream()
                    .map((final PhysicalSetConfigParserResult result) -> {
                        return Objects.toString(result.getSource(), "(unknown source)");
                    })
                    .toList()
                    ;
            final String message = new TextStringBuilder()
                    .append("more than one physical currency set is for the currency ")
                    .appendln(currency.getCurrencyCode())
                    .append(" sources => ")
                    .appendln(sources)
                    .get();
            exceptionList.add(new DuplicateCurrencyException(message));
        }
        return exceptionList;
    }

    /**
     * Iterates the results, read-only.
     *
     * @return An iterator whose {@code remove} throws {@link UnsupportedOperationException}.
     */
    @Override
    public Iterator<PhysicalSetConfigParserResult> iterator() {
        return this.resultsUnmodifiable.iterator();
    }

    /**
     * The number of results, one per physical set file read.
     *
     * @return The number of results.
     */
    @Override
    public int size() {
        return this.resultsUnmodifiable.size();
    }

    /**
     * Thrown by {@link #validateOnce()} when any file failed to load, has invalid data, or shares its currency with
     * another; it holds every such exception.
     */
    static final class ValidateOnceCompoundException extends CompoundExceptionBase {
        private static final long serialVersionUID = 1L;

        ValidateOnceCompoundException(final Collection<Throwable> throwableCollection) {
            super(throwableCollection);
        }
    }

    /**
     * Created by {@link #findDuplicateCurrencyExceptions()} for each currency that more than one physical set file is
     * for; reported inside a {@link ValidateOnceCompoundException}.
     */
    static final class DuplicateCurrencyException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        DuplicateCurrencyException(final String message) {
            super(message);
        }
    }
}
