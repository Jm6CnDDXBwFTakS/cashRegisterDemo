package com.example.cashregister.core.shared.properties;

/**
 * Sets a JVM System property for the length of a test, reloads the settings bean that reads it, and on close puts the
 * property back as it was and reloads again.
 * <p>
 * Why: a settings bean such as {@code CashRegisterProperties} reads its System property overrides only when it is
 * created or reloaded, so a test that changes a setting through a System property needs two steps, set then reload,
 * and must undo both, or a later test in the same JVM sees the changed value. One try-with-resources block does all of
 * it, and the undo runs even when the test fails. Example:
 * <pre>{@code
 * try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
 *         CashRegisterProperties.MAX_INPUT_ROWS_PROPERTY_NAME, "3", this.cashRegisterProperties::reload)) {
 *     MatcherAssert.assertThat(this.cashRegisterProperties.getMaxInputRows(), equalTo(BigInteger.valueOf(3)));
 * }
 * }</pre>
 * The variable is named {@code _}, an unnamed variable (Java 22): the block only needs the override closed, never
 * read, and {@code _} says so, where a named variable would draw an IDE's "is not used" warning (e.g. Eclipse's; javac
 * does not warn about unused variables). Unlike a named variable, {@code _} can be declared more than once in the
 * same block, as with two overrides below.
 * <p>
 * Two overrides in one block, e.g. a currency and a locale, are closed in reverse order, so each puts back the value it
 * found.
 */
public final class SystemPropertyOverride implements AutoCloseable {
    /**
     * The name of the overridden System property.
     */
    private final String name;
    /**
     * The value the property had before; {@code null} when it was not set.
     */
    private final String previousValue;
    /**
     * Reloads the settings bean, e.g. {@code cashRegisterProperties::reload}.
     */
    private final Runnable reload;

    /**
     * Private constructor; see {@link #set(String, String, Runnable)}.
     *
     * @param name The property name.
     * @param previousValue The value before the override; {@code null} when it was not set.
     * @param reload Reloads the settings bean.
     */
    private SystemPropertyOverride(final String name, final String previousValue, final Runnable reload) {
        this.name = name;
        this.previousValue = previousValue;
        this.reload = reload;
    }

    /**
     * Sets a System property and reloads the settings bean that reads it.
     *
     * @param name The property name, e.g. {@code CashRegisterProperties.MAX_INPUT_ROWS_PROPERTY_NAME}.
     * @param value The value for the test, e.g. {@code "3"}.
     * @param reload Reloads the settings bean, e.g. {@code this.cashRegisterProperties::reload}.
     *
     * @return The override; close it to put the property back.
     */
    public static SystemPropertyOverride set(final String name, final String value, final Runnable reload) {
        final String previousValue = System.getProperty(name);
        final SystemPropertyOverride override = new SystemPropertyOverride(name, previousValue, reload);
        System.setProperty(name, value);
        reload.run();
        return override;
    }

    /**
     * Puts the property back as it was, set to its previous value or cleared, and reloads the settings bean.
     */
    @Override
    public void close() {
        if (this.previousValue == null) {
            System.clearProperty(this.name);
        }
        else {
            System.setProperty(this.name, this.previousValue);
        }
        this.reload.run();
    }
}
