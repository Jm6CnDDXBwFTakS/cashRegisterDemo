package com.example.cashregister.core.money;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * Runs code with {@link NoArgToStringCheck} switched on or off, then puts the system property back as it was.
 * <p>
 * The Gradle test task switches the check on for every test; a test of the no-argument {@code toString()} itself
 * switches it off around that call. The tests run one at a time, so changing the property here is safe.
 */
final class NoArgToStringCheckForTests {
    private NoArgToStringCheckForTests() {
    }

    /**
     * Runs the supplier with the check switched on or off.
     *
     * @param enabled Whether the check is on while the supplier runs.
     * @param supplier The code to run.
     * @param <T> The type of the result.
     *
     * @return What the supplier returned.
     */
    static <T> T withCheck(final boolean enabled, final Supplier<T> supplier) {
        final String previous = System.getProperty(NoArgToStringCheck.ENABLED_PROPERTY);
        System.setProperty(NoArgToStringCheck.ENABLED_PROPERTY, Boolean.toString(enabled));
        try {
            return supplier.get();
        }
        finally {
            if (previous == null) {
                System.clearProperty(NoArgToStringCheck.ENABLED_PROPERTY);
            }
            else {
                System.setProperty(NoArgToStringCheck.ENABLED_PROPERTY, previous);
            }
        }
    }

    /**
     * Calls the no-argument {@code toString()} supplier with the check off and with the JVM's default format locale
     * set to the given one, then puts the default back; so a test of that {@code toString()} does not depend on the
     * locale of the machine it runs on.
     *
     * @param defaultLocale The default format locale while the supplier runs, e.g. {@link Locale#GERMANY}.
     * @param supplier The code to run.
     * @param <T> The type of the result.
     *
     * @return What the supplier returned.
     */
    static <T> T withDefaultLocale(final Locale defaultLocale, final Supplier<T> supplier) {
        final Locale previous = Locale.getDefault(Locale.Category.FORMAT);
        Locale.setDefault(Locale.Category.FORMAT, defaultLocale);
        try {
            return withCheck(false, supplier);
        }
        finally {
            Locale.setDefault(Locale.Category.FORMAT, previous);
        }
    }
}
