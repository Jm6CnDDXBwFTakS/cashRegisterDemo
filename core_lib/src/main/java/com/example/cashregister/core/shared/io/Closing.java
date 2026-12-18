package com.example.cashregister.core.shared.io;

import com.example.cashregister.core.shared.exceptions.SuppressedExceptions;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.function.FailableRunnable;
import org.apache.commons.lang3.function.FailableSupplier;

/**
 * Runs code that uses a resource, then closes the resource, the way try-with-resources does, except that a close
 * failure that is the very same object as the failure it would be added to is skipped.
 * <p>
 * Why not try-with-resources: when the body and the close throw the very same object, try-with-resources asks that
 * object to suppress itself, which throws an {@link IllegalArgumentException} that replaces it; see
 * {@link SuppressedExceptions#add(Throwable, Throwable)} for when that happens and why it matters. Code that would
 * otherwise use try-with-resources uses these methods instead.
 * <p>
 * Example, in place of {@code try (inputStream) { lines = IOUtils.readLines(new StrictUtf8Reader(inputStream)); }}:
 * <pre>{@code
 * lines = Closing.callThenClose(
 *         () -> {
 *             return IOUtils.readLines(new StrictUtf8Reader(inputStream));
 *         },
 *         inputStream::close);
 * }</pre>
 * The checked exceptions of the body and of the close both pass through as they are, so the caller can catch them
 * just as it would around try-with-resources; e.g. {@code inputStream::close} adds {@link java.io.IOException}.
 * <p>
 * Two more differences from try-with-resources, both from the resource being given as a method reference or lambda:
 * <ul>
 *   <li>A null resource: {@code inputStream::close} on a null {@code inputStream} throws a
 *   {@link NullPointerException} at once, before the body runs. try-with-resources skips closing a null resource and
 *   still runs the body. So pass only a resource that is not null, or one where that exception is handled anyway.</li>
 *   <li>A gap the close does not cover: after the resource is opened, the body and close lambdas are built, the
 *   method is called, and {@link #runThenClose(FailableRunnable, FailableRunnable)} builds one more lambda, all
 *   before the {@code try} inside. If any of that fails, which takes an {@link Error} such as an
 *   {@link OutOfMemoryError} or a {@link StackOverflowError}, the resource is not closed; try-with-resources has no
 *   such gap. The gap cannot be removed, only kept short: open the resource right before the call, with no other
 *   work in between.</li>
 * </ul>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Closing {
    /**
     * Calls {@code body}, then runs {@code close}, and returns what {@code body} returned.
     * <ul>
     *   <li>If {@code body} succeeds, {@code close} runs, and a close failure is thrown as it is.</li>
     *   <li>If {@code body} fails, {@code close} still runs, a close failure is added to the body's failure as
     *   suppressed (see {@link SuppressedExceptions#add(Throwable, Throwable)}), and the body's failure is thrown.</li>
     * </ul>
     *
     * @param body The code that uses the resource.
     * @param close Closes the resource, e.g. {@code inputStream::close}.
     * @param <T> The type {@code body} returns.
     * @param <E> The checked exception {@code body} may throw, or {@link RuntimeException} when it throws none.
     * @param <C> The checked exception {@code close} may throw, or {@link RuntimeException} when it throws none.
     *
     * @return What {@code body} returned.
     *
     * @throws E The failure of {@code body}, with any close failure suppressed.
     * @throws C The failure of {@code close}, when {@code body} succeeded.
     */
    public static <T, E extends Exception, C extends Exception> T callThenClose(
            final FailableSupplier<T, E> body,
            final FailableRunnable<C> close) throws E, C {
        final T result;
        try {
            result = body.get();
        }
        /* Throwable, as try-with-resources catches, so even a direct Throwable subclass still closes the resource */
        catch (final Throwable failure) {
            closeAfterFailure(close, failure);
            /* rethrown as it is; the compiler knows it can only be an E or an unchecked exception or error */
            throw failure;
        }
        close.run();
        return result;
    }

    /**
     * Runs {@code body}, then runs {@code close}; see {@link #callThenClose(FailableSupplier, FailableRunnable)}, of
     * which this is the form for a body that returns nothing.
     *
     * @param body The code that uses the resource.
     * @param close Closes the resource, e.g. {@code writer::close}.
     * @param <E> The checked exception {@code body} may throw, or {@link RuntimeException} when it throws none.
     * @param <C> The checked exception {@code close} may throw, or {@link RuntimeException} when it throws none.
     *
     * @throws E The failure of {@code body}, with any close failure suppressed.
     * @throws C The failure of {@code close}, when {@code body} succeeded.
     */
    public static <E extends Exception, C extends Exception> void runThenClose(
            final FailableRunnable<E> body,
            final FailableRunnable<C> close) throws E, C {
        callThenClose(
                () -> {
                    body.run();
                    return null;
                },
                close);
    }

    /**
     * Runs {@code close} after {@code failure}, adding any close failure, an {@link Error} included, to
     * {@code failure} as suppressed rather than letting it replace {@code failure}.
     * <p>
     * Public for code that fails before it gets to a body, e.g. a check of the arguments, and must still close the
     * resource it was handed; it then throws {@code failure} itself, so the compiler keeps its exact type. Example:
     * <pre>{@code
     * if (resultCollection == null) {
     *     final WriteResultCollectionNullException failure = new WriteResultCollectionNullException();
     *     Closing.closeAfterFailure(writer::close, failure);
     *     throw failure;
     * }
     * }</pre>
     *
     * @param close Closes the resource.
     * @param failure The failure the caller throws afterwards.
     */
    public static void closeAfterFailure(final FailableRunnable<? extends Exception> close, final Throwable failure) {
        try {
            close.run();
        }
        catch (final Throwable closeFailure) {
            SuppressedExceptions.add(failure, closeFailure);
        }
    }
}
