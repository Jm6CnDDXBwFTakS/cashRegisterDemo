package com.example.cashregister.core.shared.exceptions;

import org.apache.commons.collections4.list.AbstractListDecorator;
import org.apache.commons.text.TextStringBuilder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * A list of exceptions that can throw them all at once, so a check reports every problem rather than the first, e.g.
 * {@code list.add(owedFailure); list.add(tenderedFailure); list.checkAndThrow();} throws one
 * {@link CheckAndThrowCompoundException} holding both.
 */
public final class ExceptionList extends AbstractListDecorator<Throwable> {
    /** Serialization version ({@link AbstractListDecorator} is {@link java.io.Serializable}). */
    private static final long serialVersionUID = 1L;

    /**
     * The list every {@link AbstractListDecorator} method forwards to.
     * <p>
     * Why {@code ArrayList} and not {@code List}: this list is serializable, e.g. inside a
     * {@link CompoundExceptionBase}, and {@code ArrayList} is too, while {@code List} is not; declaring the field's
     * actual type lets the compiler check that ({@code javac -Xlint:serial}).
     */
    private final ArrayList<Throwable> decorated;

    /**
     * Creates an empty list.
     */
    public ExceptionList() {
        this.decorated = new ArrayList<>();
    }

    /**
     * Throws every exception in this list at once, as a {@link CheckAndThrowCompoundException}; does nothing when the
     * list is empty.
     *
     * @throws CheckAndThrowCompoundException When this list is not empty.
     */
    public void checkAndThrow() {
        if (! this.isEmpty()) {
            throw new CheckAndThrowCompoundException(this);
        }
    }

    /**
     * Gives the list every {@link AbstractListDecorator} method forwards to.
     *
     * @return The delegate.
     */
    @Override
    protected List<Throwable> decorated() {
        return this.decorated;
    }

    /**
     * Lists the exceptions, one per line, after the class name.
     *
     * @return The string.
     */
    @Override
    public String toString() {
        final TextStringBuilder textStringBuilder = new TextStringBuilder();
        for (final Throwable exception : this) {
            textStringBuilder.append("    ").appendln(exception);
        }
        final String message = String.format(
                "%s%s%s",
                this.getClass().getName(),
                System.lineSeparator(),
                textStringBuilder.get());
        return message;
    }

    /**
     * Thrown by {@link #checkAndThrow()} when the list is not empty; holds every exception in it. Public, unlike the
     * other compound exceptions, because the callers of {@code checkAndThrow()} are in other packages.
     */
    public static final class CheckAndThrowCompoundException extends CompoundExceptionBase {
        private static final long serialVersionUID = 1L;

        CheckAndThrowCompoundException(final Collection<Throwable> throwableCollection) {
            super(throwableCollection);
        }
    }
}
