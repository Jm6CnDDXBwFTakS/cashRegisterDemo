package com.example.cashregister.core.shared.exceptions;

/**
 * The base class of the exceptions that mean the user's input was wrong, as opposed to a failure of the application
 * or its environment.
 * <p>
 * Why: a front end treats the two differently. A REST layer answers invalid input with 400 Bad Request (the client
 * can fix its request) and any other failure with 500 (it cannot); a command-line front end might show invalid input
 * as a hint to retype, and anything else as an error.
 * <p>
 * The type of the thrown exception alone decides; no cause chain needs to be searched. So a REST layer can map it
 * with Spring's own exception handlers, as rest_demo_app's {@code ChangeExceptionHandler} does: a method annotated
 * {@code @ExceptionHandler(InvalidInputExceptionBase.class)} answers 400, and one annotated
 * {@code @ExceptionHandler(CashRegisterExceptionBase.class)} answers 500 (Spring picks the most specific match).
 * <p>
 * Where the rule applies: core_lib and tango_lib, i.e. what a REST layer calls (the parsers, the change calculator
 * registry, the workflow runner). The REPL and desktop front ends may follow it, but do not have to: they report
 * every error the same way, and the REST layer does not go through them.
 * <p>
 * What counts as invalid input: anything the user typed, sent or chose that the application cannot use. For example:
 * an amount that does not parse, has too many decimals, or is negative; owed and tendered in different currencies, or
 * less tendered than owed; JSON or Tango text that does not parse, has too many rows, or is too large; an empty list
 * of rows; an unknown change calculator name; an input file that does not exist or is not a regular file.
 * <p>
 * What does not count: a {@code null} argument passed by code (a programming error, even when it is a check on an
 * input path); the application's own configuration (the properties files, the physical currency sets); and failures
 * of files, writers, the terminal or the JVM. Those extend {@link CashRegisterExceptionBase} directly.
 * <p>
 * Wrappers: where the project wraps an exception it caught, the wrapper's type must still say whose fault it is, so
 * each such catch is split in two, with one exception class for each side. Example, from the JSON parser:
 * <pre>{@code
 * catch (final InvalidInputExceptionBase exception) {
 *     throw new ParseInputStreamInvalidInputException(exception);  // extends InvalidInputExceptionBase
 * }
 * catch (final Exception exception) {
 *     throw new ParseInputStreamOtherException(exception);         // extends CashRegisterExceptionBase
 * }
 * }</pre>
 * Where a JDK exception can only mean invalid input, the catch takes just that type, e.g. the
 * {@link java.nio.file.InvalidPathException} of a filename that is not a valid path, in
 * {@code InputStreamTranslatorFilename}, and anything else passes unwrapped.
 * <p>
 * Groups of reasons: when several reasons are reported together and any one of them is invalid input, the group is
 * invalid input, even when there are other failures too. The user has to fix their input first; the other failures
 * show up when they try again. E.g. {@code ChangeCalculatorBase.InvalidCalculateChangeArgsException} and its
 * counterpart {@code InvalidCalculateChangeArgsFailureException}. A {@link CompoundExceptionBase} cannot be an
 * {@code InvalidInputExceptionBase} itself (a class has only one parent), so the code that reports a group picks the
 * exception that says which it is, as there.
 * <p>
 * Rows of a batch: a calculation does not throw for one bad row; each row's
 * {@code CalculateChangeResult.getOutputResultExceptionList()} holds its exceptions instead, so no exception handler
 * sees them. The same rule applies there: the first exception in that list says whose fault the row's failure is,
 * e.g. {@code InvalidCalculateChangeArgsException} (invalid input) or {@code CalculateImplException} (a failure).
 * How a REST layer answers a batch with both kinds of rows is left to that layer.
 */
public abstract class InvalidInputExceptionBase extends CashRegisterExceptionBase {
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception with a message and no cause.
     *
     * @param message The message; says what is wrong with the input, e.g.
     * {@code "the tendered value must not be less than the owed value"}.
     */
    protected InvalidInputExceptionBase(final String message) {
        super(message);
    }

    /**
     * Creates the exception with a message and the exception that caused it.
     *
     * @param message The message; says what is wrong with the input.
     * @param cause The exception that caused this one, e.g. the parser's own exception.
     */
    protected InvalidInputExceptionBase(final String message, final Throwable cause) {
        super(message, cause);
    }
}
