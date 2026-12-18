package com.example.cashregister.core.money;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.collections4.MultiSet;

import java.util.Collection;
import java.util.Currency;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Sums currency values and pieces of one currency, e.g. a quarter, a dime and a nickel sum to 0.40 USD; used to check
 * that a converter's pieces add up to the change.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CurrencySumUtils {
    /**
     * Sums currency values of one currency, e.g. 1.00 USD and 0.25 USD sum to 1.25 USD.
     *
     * @param currencyValueCollection The collection to sum.
     *
     * @return The sum of the collection.
     *
     * @throws SumCurrencyValueNullCollectionException When {@code currencyValueCollection} is null.
     * @throws SumCurrencyValueEmptyCollectionException When {@code currencyValueCollection} is empty.
     * @throws SumCurrencyValueCurrencyMismatchException When the values are not all of one currency.
     * @see CurrencyValue
     */
    public static CurrencyValue sumCurrencyValue(final Collection<CurrencyValue> currencyValueCollection) {
        if (currencyValueCollection == null) {
            throw new SumCurrencyValueNullCollectionException();
        }
        if (currencyValueCollection.isEmpty()) {
            throw new SumCurrencyValueEmptyCollectionException();
        }

        final CurrencyValue firstValue = currencyValueCollection.iterator().next();
        final Currency currency = firstValue.getCurrency();
        checkSameCurrency(currency, currencyValueCollection);
        final CurrencyValue zero = CurrencyValue.getZero(currency);

        final CurrencyValue sum = currencyValueCollection
                .stream()
                .reduce(zero, CurrencyValue::add)
                ;
        return sum;
    }

    /**
     * Checks that every value is of the currency; amounts of different currencies cannot be summed.
     *
     * @param currency The currency; all elements in the collection must be this currency.
     * @param currencyValueCollection The collection of currency values to check.
     *
     * @throws SumCurrencyValueCurrencyMismatchException When at least one value in the collection does not match
     * {@code currency}.
     */
    private static void checkSameCurrency(
            final Currency currency,
            final Collection<CurrencyValue> currencyValueCollection) {
        final boolean isAnyCurrencyDifferent = currencyValueCollection
                .stream()
                .map(CurrencyValue::getCurrency)
                .anyMatch((final Currency valueCurrency) -> {
                    return ! currency.equals(valueCurrency);
                })
                ;
        if (isAnyCurrencyDifferent) {
            throw new SumCurrencyValueCurrencyMismatchException();
        }
    }

    /**
     * Sums the values of pieces of one currency.
     * <p>
     * A {@link MultiSet}, which is what the converters return, is summed one kind of piece at a time, as the piece's
     * value times its count: e.g. 10,000,000 hundred dollar bills is one multiplication, {@code 10000 * 10000000},
     * instead of a list of 10,000,000 values, which would run out of memory. Any other collection is summed element by
     * element.
     *
     * @param physicalCurrencyCollection The collection to sum.
     *
     * @return The sum of the collection.
     *
     * @throws SumPhysicalCurrencyNullCollectionException When {@code physicalCurrencyCollection} is null.
     * @throws SumPhysicalCurrencyEmptyCollectionException When {@code physicalCurrencyCollection} is empty.
     * @throws SumCurrencyValueCurrencyMismatchException When the pieces are not all of one currency; thrown by the
     * {@link #sumCurrencyValue(Collection)} this method ends with.
     * @see CurrencyValue
     * @see PhysicalCurrency
     */
    public static CurrencyValue sumPhysicalCurrency(final Collection<PhysicalCurrency> physicalCurrencyCollection) {
        if (physicalCurrencyCollection == null) {
            throw new SumPhysicalCurrencyNullCollectionException();
        }
        if (physicalCurrencyCollection.isEmpty()) {
            throw new SumPhysicalCurrencyEmptyCollectionException();
        }
        final List<CurrencyValue> currencyValues;
        if (physicalCurrencyCollection instanceof final MultiSet<PhysicalCurrency> multiSet) {
            currencyValues = multiSet.entrySet()
                    .stream()
                    .map(CurrencySumUtils::entryValue)
                    .collect(Collectors.toList())
                    ;
        }
        else {
            currencyValues = physicalCurrencyCollection
                    .stream()
                    .map(PhysicalCurrency::getCurrencyValue)
                    .collect(Collectors.toList())
                    ;
        }
        return sumCurrencyValue(currencyValues);
    }

    /**
     * The value of all the pieces of one multiset entry: the piece's value times its count; e.g. a quarter with count
     * 3 is 75 cents.
     *
     * @param entry The multiset entry.
     *
     * @return The entry's total value, in the piece's currency.
     */
    private static CurrencyValue entryValue(final MultiSet.Entry<PhysicalCurrency> entry) {
        final CurrencyValue pieceValue = entry.getElement()
                .getCurrencyValue();
        final UnitValue total = pieceValue.getUnitValue().multiply(entry.getCount());
        return CurrencyValue.builder()
                .unitValue(total)
                .currency(pieceValue.getCurrency())
                .build()
                ;
    }

    /**
     * Thrown by {@link #sumCurrencyValue(Collection)} when the collection is {@code null}.
     */
    public static final class SumCurrencyValueNullCollectionException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        SumCurrencyValueNullCollectionException() {
            super("currency value collection must not be null");
        }
    }

    /**
     * Thrown by {@link #sumCurrencyValue(Collection)} when the collection is empty, which has no currency to give the
     * sum.
     */
    public static final class SumCurrencyValueEmptyCollectionException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        SumCurrencyValueEmptyCollectionException() {
            super("currency value collection must not be empty");
        }
    }

    /**
     * Thrown by {@link #sumCurrencyValue(Collection)}, and so by {@link #sumPhysicalCurrency(Collection)}, when the
     * values are not all of one currency, e.g. 1.00 USD and 1.00 EUR; amounts of different currencies cannot be summed.
     */
    public static final class SumCurrencyValueCurrencyMismatchException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        SumCurrencyValueCurrencyMismatchException() {
            super("all elements in the collection must be of the same Currency");
        }
    }

    /**
     * Thrown by {@link #sumPhysicalCurrency(Collection)} when the collection is {@code null}.
     */
    public static final class SumPhysicalCurrencyNullCollectionException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        SumPhysicalCurrencyNullCollectionException() {
            super("physical currency collection must not be null");
        }
    }

    /**
     * Thrown by {@link #sumPhysicalCurrency(Collection)} when the collection is empty, which has no currency to give
     * the sum.
     */
    public static final class SumPhysicalCurrencyEmptyCollectionException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        SumPhysicalCurrencyEmptyCollectionException() {
            super("physical currency collection must not be empty");
        }
    }
}
