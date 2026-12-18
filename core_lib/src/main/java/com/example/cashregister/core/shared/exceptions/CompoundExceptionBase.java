package com.example.cashregister.core.shared.exceptions;

import java.util.Collection;

/**
 * The base of the exceptions that hold several exceptions, so that one throw reports every problem, e.g. every
 * broken physical set file at startup.
 * <p>
 * Why abstract: following the rule of one exception class for one place that throws, each place that throws a compound
 * exception has its own final subclass, named after its method, e.g.
 * {@code ChangeCalculatorBase.CalculateCompoundException} or {@link ExceptionList.CheckAndThrowCompoundException}. A
 * caller that cares which failure happened catches the subclass; code that handles any compound exception the same
 * way tests for this base class, e.g. the REPL's error output checks each exception of the cause chain with
 * {@code instanceof} and writes each contained exception. Example:
 * <pre>{@code
 * static final class ValidateCompoundException extends CompoundExceptionBase {
 *     ValidateCompoundException(final Collection<Throwable> throwableCollection) {
 *         super(throwableCollection);
 *     }
 * }
 * }</pre>
 */
public abstract class CompoundExceptionBase extends CashRegisterExceptionBase {
    private static final long serialVersionUID = 1L;

    /**
     * The exceptions this one holds.
     */
    private final ExceptionList exceptionList;

    /**
     * Creates the exception, holding the exceptions of the collection.
     * <p>
     * The list is filled through the field, not through {@link #getExceptionList()}: that method can be overridden,
     * and an override called from this constructor would run before the subclass's own fields are set (javac's
     * {@code this-escape} warning).
     *
     * @param throwableCollection The exceptions to hold.
     */
    protected CompoundExceptionBase(final Collection<Throwable> throwableCollection) {
        super(summaryMessage(throwableCollection));
        this.exceptionList = new ExceptionList();
        this.exceptionList.addAll(throwableCollection);
    }

    /**
     * Builds the summary used as this exception's message, so {@link #getMessage()} is never null. Loggers and IDE
     * consoles that print only the message still show how many exceptions occurred; the full list of contained
     * exceptions stays in {@link #toString()}.
     * <p>
     * Example: a collection of 3 throwables gives {@code "3 exception(s) occurred"}.
     *
     * @param throwableCollection The collection this exception is built from.
     *
     * @return The summary message.
     */
    private static String summaryMessage(final Collection<Throwable> throwableCollection) {
        return String.format("%d exception(s) occurred", throwableCollection.size());
    }

    /**
     * The exceptions this one holds, so a caller can report each of them, not only the summary message.
     *
     * @return The exceptions, in the order of the collection given to the constructor.
     */
    public ExceptionList getExceptionList() {
        return this.exceptionList;
    }

    /**
     * The usual exception text, then every held exception.
     *
     * @return The string.
     */
    @Override
    public String toString() {
        final String message = String.format(
                "%s%s  %s",
                super.toString(),
                System.lineSeparator(),
                this.getExceptionList().toString());
        return message;
    }
}
