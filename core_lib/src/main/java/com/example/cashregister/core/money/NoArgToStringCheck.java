package com.example.cashregister.core.money;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * A check, switched on for the test runs of the build, that application code never calls the no-argument
 * {@code toString()} of {@link CurrencyValue} or {@link PhysicalCurrency}, but always says which locale to format in,
 * with {@code toString(Locale)} (or {@link PhysicalCurrencyFormat} for change).
 * <p>
 * Why: the no-argument {@code toString()} formats in the JVM's default locale, so output written with it would depend
 * on the machine it runs on, instead of on the locale the output code chose. It is kept, since debuggers, log
 * statements, and test-framework messages call it, but application code should not.
 * <p>
 * How: the Gradle {@code test} task sets the system property {@link #ENABLED_PROPERTY} to {@code true} (see the root
 * {@code build.gradle}). Then each no-argument {@code toString()} looks at who called it: the nearest frame on the
 * stack that is either application code ({@code com.example.cashregister.*}) or a test framework (JUnit, Hamcrest,
 * Mockito, opentest4j).
 * <ul>
 *     <li>Application code, e.g. {@code "owed " + owed} in {@code com.example.cashregister...}: the call fails with
 *     {@link CheckCalledByApplicationException}, so the build fails.</li>
 *     <li>A test framework, e.g. Hamcrest describing a failed {@code assertThat}: allowed, so a failing test still
 *     shows its own message.</li>
 * </ul>
 * Library frames in between are looked through: e.g. if a results writer had Jackson's {@code ToStringSerializer} write
 * a value, the call would count as the results writer's. Outside the Gradle test runs (the applications, or tests run
 * from an IDE) the property is not set, and the check does nothing.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class NoArgToStringCheck {
    /**
     * The system property which switches the check on, when {@code true}.
     */
    static final String ENABLED_PROPERTY = "cashregister.no-arg-to-string-check.enabled";

    /**
     * The package prefix of application (and test) code.
     */
    private static final String APPLICATION_PACKAGE = "com.example.cashregister.";

    /**
     * The package prefixes of the test frameworks, which may call the no-argument {@code toString()} to describe a
     * value.
     */
    private static final List<String> TEST_FRAMEWORK_PACKAGES = List.of(
            "org.junit.",
            "org.opentest4j.",
            "org.hamcrest.",
            "org.mockito.");

    /**
     * Fails if the check is switched on and the no-argument {@code toString()} of {@code owner} was called by
     * application code; called first thing in that {@code toString()}.
     *
     * @param owner The class whose no-argument {@code toString()} is running, e.g. {@code CurrencyValue.class}.
     *
     * @throws CheckCalledByApplicationException When the check is on and the caller is application code.
     */
    static void check(final Class<?> owner) {
        if (! Boolean.getBoolean(ENABLED_PROPERTY)) {
            return;
        }
        final String ownName = NoArgToStringCheck.class.getName();
        final String ownerName = owner.getName();
        final Optional<String> caller = StackWalker.getInstance()
                .walk((final Stream<StackWalker.StackFrame> frames) -> {
                    return frames
                            .map(StackWalker.StackFrame::getClassName)
                            .filter((final String className) -> {
                                return ! className.equals(ownName) && ! className.equals(ownerName);
                            })
                            .filter(NoArgToStringCheck::isApplicationOrTestFramework)
                            .findFirst()
                            ;
                });
        final boolean calledByApplication = caller
                .map((final String className) -> {
                    return className.startsWith(APPLICATION_PACKAGE);
                })
                .orElse(false);
        if (calledByApplication) {
            throw new CheckCalledByApplicationException(ownerName, caller.get());
        }
    }

    /**
     * Whether a stack frame's class is application code or a test framework, i.e. a caller the check decides on; any
     * other class, e.g. from the JDK, Jackson, or Commons, is looked through.
     *
     * @param className The class name of the frame.
     *
     * @return {@code true} for application code or a test framework.
     */
    private static boolean isApplicationOrTestFramework(final String className) {
        return className.startsWith(APPLICATION_PACKAGE)
                || TEST_FRAMEWORK_PACKAGES
                        .stream()
                        .anyMatch(className::startsWith);
    }

    /**
     * Thrown by {@link #check(Class)} when the check is on and application code called a no-argument
     * {@code toString()}.
     */
    static final class CheckCalledByApplicationException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception, with a message that names both classes and the property that turns the check on.
         *
         * @param ownerName The class whose no-argument {@code toString()} was called.
         * @param callerName The application class which called it.
         */
        CheckCalledByApplicationException(final String ownerName, final String callerName) {
            super("the no-argument toString() of " + ownerName + " was called by " + callerName
                    + "; call toString(Locale) instead (this check is on because the system property "
                    + ENABLED_PROPERTY + " is true)");
        }
    }
}
