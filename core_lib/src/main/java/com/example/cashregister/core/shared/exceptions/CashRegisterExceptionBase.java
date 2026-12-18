package com.example.cashregister.core.shared.exceptions;

/**
 * The base class of every exception this project's main code defines, in every module. Test code may define others,
 * e.g. a mock {@link Error}, to simulate failures from outside the project.
 * <p>
 * Why one base: a caller can tell the project's own failures from anything else by type. Code that handles any project
 * failure the same way catches this class; code that cares which failure happened catches the specific subclass. The
 * subclass {@link InvalidInputExceptionBase} marks the user's fault, e.g. 400 rather than 500 in a REST layer; see
 * there.
 * <p>
 * Why abstract: following the project's rule of one exception class for each place that throws, every exception is a
 * {@code final} subclass named after the method that throws it, e.g.
 * {@code CurrencyValue.CompareToDifferentCurrencyException}; this class is never thrown itself. Example:
 * <pre>{@code
 * static final class ReadStringException extends CashRegisterExceptionBase {
 *     private static final long serialVersionUID = 1L;
 *
 *     ReadStringException(final Throwable cause) {
 *         super("could not read string", cause);
 *     }
 * }
 * }</pre>
 * Unchecked, like the JDK's own {@link IllegalArgumentException}: callers are not forced to catch what they cannot
 * handle.
 * <p>
 * The deliberate exceptions to the rule: {@code ByteLimitInputStream}'s three exceptions extend
 * {@link java.io.IOException}; see {@code ByteLimitInputStream.ByteLimitExceededException} for why.
 */
public abstract class CashRegisterExceptionBase extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception with a message and no cause.
     *
     * @param message The message; says what failed, e.g. {@code "could not create temp file"}.
     */
    protected CashRegisterExceptionBase(final String message) {
        super(message);
    }

    /**
     * Creates the exception with a message and the exception that caused it.
     *
     * @param message The message; says what failed, e.g. {@code "could not create temp file"}.
     * @param cause The exception that caused this one.
     */
    protected CashRegisterExceptionBase(final String message, final Throwable cause) {
        super(message, cause);
    }
}
