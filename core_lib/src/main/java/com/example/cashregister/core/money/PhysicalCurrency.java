package com.example.cashregister.core.money;

import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.util.Locale;

/**
 * One coin or note, e.g. {@code quarter [$0.25 (USD)]}: a name and a value. Immutable. Sorts largest first, the order
 * change is given in.
 * <p>
 * Identity: a piece is identified by its {@link #getCurrencyValue() currency value} alone; its name is only a label.
 * {@link #equals(Object)} and {@link #hashCode()} therefore use the currency value only, the same thing
 * {@link #compareTo(PhysicalCurrency)} uses, so the two agree: two pieces compare as 0 exactly when they are equal.
 * Sorted collections, such as the change multisets, rely on that agreement; they treat pieces that compare as 0 as the
 * same piece. Example: {@code penny [$0.01 (USD)]} and {@code cent [$0.01 (USD)]} are equal.
 * <p>
 * Why the value is enough: within a currency, no two pieces may have the same value. Loading a currency's physical
 * set rejects duplicate values (see {@code PhysicalSetConfigParserResult}), because the change calculators look pieces
 * up by value. That check runs on the configuration data before any {@code PhysicalCurrency} exists, so this equality
 * cannot hide a duplicate.
 * <p>
 * The class is {@code final}, so no subclass can change what equality means (a subclass that added a field to
 * {@code equals} would break its symmetry with this class).
 */
@Builder
@Getter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public final class PhysicalCurrency implements Comparable<PhysicalCurrency> {
    // Lombok copies a field's Javadoc to the getter and builder method it generates: the @param tag goes to the
    // builder method and the @return tag to the getter (the field itself keeps neither).
    /**
     * The value of this piece, e.g. 0.25 USD for a quarter.
     *
     * @param currencyValue The value of this piece.
     * @return The value of this piece.
     */
    @lombok.NonNull
    @EqualsAndHashCode.Include
    private final CurrencyValue currencyValue;

    /**
     * The name of this piece, only a label, e.g. {@code penny}.
     *
     * @param name The name of this piece.
     * @return The name of this piece.
     */
    @lombok.NonNull
    private final String name;

    /**
     * Starts building a physical currency; e.g.
     * {@code PhysicalCurrency.builder().currencyValue(value).name("penny").build()}.
     * <p>
     * Written here, rather than left to Lombok's {@code @Builder}, only so it can carry this Javadoc; Lombok skips
     * generating a builder method that already exists.
     *
     * @return A new, empty builder.
     */
    public static PhysicalCurrencyBuilder builder() {
        return new PhysicalCurrencyBuilder();
    }

    /**
     * Compares this piece to another by value, the larger first, the order change is given in. Example:
     * a nickel compared to a penny gives -1, a penny compared to a nickel gives 1. Like
     * {@link CurrencyValue#compareTo(CurrencyValue)}, it throws if the two pieces are of different currencies.
     *
     * @param right The physical currency to compare, of the same currency.
     *
     * @return -1 when this has a higher value than right (so this sorts first), 0 when both have the same value (and so
     * are {@link #equals(Object) equal}), 1 when this has a lower value than right.
     *
     * @throws NullPointerException When {@code right} is null, as {@link Comparable#compareTo(Object)} specifies.
     */
    @Override
    public int compareTo(final PhysicalCurrency right) {
        final CurrencyValue rightValue = right.getCurrencyValue();
        final CurrencyValue thisValue = this.getCurrencyValue();
        /* reversed, right before this, so the larger piece sorts first */
        return rightValue.compareTo(thisValue);
    }

    /**
     * Formats this piece in the JVM's default format locale, e.g. {@code "penny [$0.01 (USD)]"} on a JVM whose default
     * locale is en-US. For debuggers, log statements, and test-framework messages only, like
     * {@link CurrencyValue#toString()}.
     *
     * @return This piece formatted in the JVM's default format locale.
     *
     * @see Locale#getDefault(Locale.Category)
     */
    @Override
    public String toString() {
        NoArgToStringCheck.check(PhysicalCurrency.class);
        final Locale locale = Locale.getDefault(Locale.Category.FORMAT);
        return this.toString(locale);
    }

    /**
     * Formats this piece in the locale, its value as {@link CurrencyValue#toString(Locale)} gives it, e.g.
     * {@code "20 euro cent coin [0,20 € (EUR)]"} in de-DE.
     *
     * @param locale The locale to format in.
     *
     * @return This piece formatted in the locale.
     */
    public String toString(final Locale locale) {
        final String returnValue = String.format(
                "%s [%s]",
                this.getName(),
                this.getCurrencyValue().toString(locale));
        return returnValue;
    }

    /**
     * Builds {@link PhysicalCurrency}; Lombok's {@code @Builder} generates the field-setting methods
     * ({@code currencyValue(...)}, {@code name(...)}) into this class.
     * <p>
     * Declared here, rather than left entirely to Lombok, only so the class and its {@link #build()} method can carry
     * Javadoc; Lombok fills in whatever a declared builder class leaves out.
     */
    public static class PhysicalCurrencyBuilder {
        /**
         * Creates an empty builder; use {@link PhysicalCurrency#builder()}.
         */
        PhysicalCurrencyBuilder() {
        }

        /**
         * Builds the physical currency from the values set on this builder.
         *
         * @return The new physical currency.
         *
         * @throws NullPointerException When {@code currencyValue} or {@code name} was not set (both are
         * {@code @NonNull}).
         */
        public PhysicalCurrency build() {
            return new PhysicalCurrency(this.currencyValue, this.name);
        }
    }
}
