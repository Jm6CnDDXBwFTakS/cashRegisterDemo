package com.example.cashregister.core.output;

import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import org.apache.commons.collections4.MultiSet;

import java.util.Locale;

/**
 * One kind of coin or note in some change, and how many of it, as output data. Example, for en-US:
 * {@code { "name" : "quarter", "value" : "$0.25 (USD)", "count" : 3 }}.
 * <p>
 * Why fields rather than one string such as {@code quarter [$0.25 (USD)]:3}: a client can total, sort or show the
 * pieces without parsing text.
 *
 * @param name The piece's name, e.g. {@code quarter}.
 * @param value The piece's value, formatted in the output locale, e.g. {@code $0.25 (USD)}.
 * @param count How many of the piece the change holds, e.g. {@code 3}.
 */
@JsonPropertyOrder({"name", "value", "count"})
public record PieceOutput(String name, String value, int count) {
    /**
     * Describes one entry of a change multiset: the piece and its count.
     *
     * @param entry The entry, e.g. quarter with count 3.
     * @param outputLocale The locale to format the value in.
     *
     * @return The entry's output.
     */
    static PieceOutput of(final MultiSet.Entry<PhysicalCurrency> entry, final Locale outputLocale) {
        final PhysicalCurrency piece = entry.getElement();
        final String name = piece.getName();
        final CurrencyValue currencyValue = piece.getCurrencyValue();
        final String value = currencyValue.toString(outputLocale);
        final int count = entry.getCount();
        return new PieceOutput(name, value, count);
    }
}
