package com.example.cashregister.core.shared.exceptions;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

/**
 * One exception as output data: what kind it is, what it says, and whose fault it is. Example, as JSON:
 * <pre>{@code
 * { "type" : "TenderedValueLessThanOwedValueException",
 *   "message" : "the tendered value must not be less than the owed value",
 *   "invalidInput" : true }
 * }</pre>
 * <p>
 * Why not the exception's {@code toString()}: that is one string, {@code com.example...Outer$Inner: message}, which a
 * reader has to take apart again, and a {@link CompoundExceptionBase} writes every held exception into it, with line
 * breaks. As separate fields, a client can show the message, group by type, or tell a user's mistake from an
 * application failure without parsing text.
 *
 * @param type The exception class's simple name, e.g. {@code TenderedValueLessThanOwedValueException}; short, since
 * the package says nothing to a reader of the output.
 * @param message The exception's message; {@code null} when it has none.
 * @param invalidInput Whether the exception is an {@link InvalidInputExceptionBase}, i.e. the user's input was wrong,
 * rather than the application or its environment failing; see there.
 */
@JsonPropertyOrder({"type", "message", "invalidInput"})
public record ErrorOutput(String type, String message, boolean invalidInput) {
    /**
     * Describes one exception, as it is; a compound exception is not expanded here (see
     * {@link #listOf(Collection)}).
     *
     * @param throwable The exception.
     *
     * @return Its output.
     */
    public static ErrorOutput of(final Throwable throwable) {
        final Class<? extends Throwable> throwableClass = throwable.getClass();
        final String type = throwableClass.getSimpleName();
        final String message = throwable.getMessage();
        final boolean invalidInput = throwable instanceof InvalidInputExceptionBase;
        return new ErrorOutput(type, message, invalidInput);
    }

    /**
     * Describes a list of exceptions, flattened: each {@link CompoundExceptionBase} is replaced by the exceptions it
     * holds, at any depth, since the compound itself only says how many there are; and each exception is listed once,
     * in the order first met. Example: {@code [A, Compound[B, Compound[C]], B]} gives {@code [A, B, C]}.
     * <p>
     * "Once" means the same exception object: two exceptions of the same type with the same message are both listed,
     * since they may be about different values.
     *
     * @param throwables The exceptions.
     *
     * @return Their outputs, as an unmodifiable list.
     */
    public static List<ErrorOutput> listOf(final Collection<? extends Throwable> throwables) {
        return throwables
                .stream()
                .flatMap(ErrorOutput::partsOf)
                .distinct()
                .map(ErrorOutput::of)
                .toList()
                ;
    }

    /**
     * The exceptions that one exception stands for: the parts of a compound exception, each expanded in turn, or the
     * exception itself.
     * <p>
     * {@link Throwable} does not override {@code equals}, so the {@code distinct()} of {@link #listOf(Collection)}
     * drops only repeats of the same object.
     *
     * @param throwable The exception.
     *
     * @return The exceptions it stands for.
     */
    private static Stream<Throwable> partsOf(final Throwable throwable) {
        if (throwable instanceof final CompoundExceptionBase compoundException) {
            final ExceptionList parts = compoundException.getExceptionList();
            return parts
                    .stream()
                    .flatMap(ErrorOutput::partsOf)
                    ;
        }
        return Stream.of(throwable);
    }
}
