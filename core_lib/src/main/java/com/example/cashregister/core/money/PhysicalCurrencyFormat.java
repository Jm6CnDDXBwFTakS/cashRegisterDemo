package com.example.cashregister.core.money;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.collections4.MultiSet;

import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Formats a multiset of physical currency, i.e. some change, for output in a given locale.
 * <p>
 * Why: {@code MultiSet.toString()} would format each piece with the no-argument {@link PhysicalCurrency#toString()},
 * in the JVM's default locale (see {@link NoArgToStringCheck}). The text is the same as {@code MultiSet.toString()}
 * would give for the locale, e.g. for en-US:
 * <pre>
 * [two euro coin [€2.00 (EUR)]:1, 50 euro cent coin [€0.50 (EUR)]:1]
 * </pre>
 *
 * @see PhysicalCurrency#toString(Locale)
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PhysicalCurrencyFormat {
    /**
     * Formats the change as {@code [piece:count, piece:count, ...]}, each piece formatted with
     * {@link PhysicalCurrency#toString(Locale)}, in the multiset's own order (largest piece first for the sorted
     * multisets of change); {@code []} when there is no change.
     *
     * @param change The change to format.
     * @param locale The locale to format each piece in.
     *
     * @return The formatted change.
     *
     * @throws FormatChangeNullException When {@code change} is null.
     * @throws FormatLocaleNullException When {@code locale} is null.
     */
    public static String format(final MultiSet<PhysicalCurrency> change, final Locale locale) {
        if (change == null) {
            throw new FormatChangeNullException();
        }
        if (locale == null) {
            throw new FormatLocaleNullException();
        }
        final String entries = change.entrySet()
                .stream()
                .map((final MultiSet.Entry<PhysicalCurrency> entry) -> {
                    final PhysicalCurrency piece = entry.getElement();
                    final String formattedPiece = piece.toString(locale);
                    final int count = entry.getCount();
                    return formattedPiece + ":" + count;
                })
                .collect(Collectors.joining(", "))
                ;
        return "[" + entries + "]";
    }

    /**
     * Thrown by {@link #format(MultiSet, Locale)} when the change is {@code null}.
     */
    public static final class FormatChangeNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        FormatChangeNullException() {
            super("change must not be null");
        }
    }

    /**
     * Thrown by {@link #format(MultiSet, Locale)} when the locale is {@code null}.
     */
    public static final class FormatLocaleNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        FormatLocaleNullException() {
            super("locale must not be null");
        }
    }
}
