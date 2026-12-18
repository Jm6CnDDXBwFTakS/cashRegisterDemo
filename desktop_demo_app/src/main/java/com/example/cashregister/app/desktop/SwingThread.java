package com.example.cashregister.app.desktop;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.swing.SwingUtilities;
import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * Runs code on the Swing event dispatch thread (EDT) and waits for its result.
 * <p>
 * Why: Swing components, and the AWT windows they live in, must be created, shown, changed, and disposed on the EDT,
 * the single thread that also paints them and handles their events. Code running on another thread, such as Spring
 * Boot's main thread, which runs {@code DesktopRunner}, can race with that thread: a window may paint half built,
 * or not respond. {@link SwingUtilities#invokeAndWait(Runnable)} hands the code to the EDT and blocks until it is
 * done; this class adds a return value and passes exceptions through unchanged.
 * <p>
 * Example: {@code final JFrame frame = SwingThread.callAndWait(() -> { return new JFrame(); });}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class SwingThread {
    /**
     * Runs the supplier on the EDT, waits for it, and returns its result. When called on the EDT already, the supplier
     * simply runs, since {@link SwingUtilities#invokeAndWait(Runnable)} must not be called from the EDT itself.
     *
     * @param supplier The code to run.
     * @param <T> The result type.
     *
     * @return The supplier's result.
     *
     * @throws RuntimeException Any runtime exception the supplier throws, unchanged.
     * @throws Error Any error the supplier throws, unchanged.
     * @throws CallAndWaitInterruptedException When this thread is interrupted while waiting; the interrupt flag is set
     * again, so callers can still see it. The supplier is then cancelled: if the EDT has not started it yet, it never
     * runs. Why: {@code invokeAndWait} has already queued it, so without this it would still run after the caller had
     * given up, e.g. show a frame for sample files the caller deletes as it cleans up. A supplier the EDT has already
     * started runs to its end, since the EDT cannot be stopped part way.
     */
    static <T> T callAndWait(final Supplier<T> supplier) {
        if (SwingUtilities.isEventDispatchThread()) {
            return supplier.get();
        }
        final AtomicReference<T> result = new AtomicReference<>();
        /* set when the caller gives up waiting, so a supplier still in the EDT's queue is skipped */
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        try {
            SwingUtilities.invokeAndWait(() -> {
                if (cancelled.get()) {
                    return;
                }
                final T value = supplier.get();
                result.set(value);
            });
        }
        catch (final InvocationTargetException exception) {
            /* a Supplier cannot throw a checked exception, so the cause is a RuntimeException or an Error */
            final Throwable cause = exception.getCause();
            if (cause instanceof final Error error) {
                throw error;
            }
            throw (RuntimeException) cause;
        }
        catch (final InterruptedException exception) {
            cancelled.set(true);
            Thread.currentThread().interrupt();
            throw new CallAndWaitInterruptedException(exception);
        }
        return result.get();
    }

    /**
     * Thrown by {@link #callAndWait(Supplier)} when the calling thread is interrupted while it waits for the EDT.
     */
    static final class CallAndWaitInterruptedException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception.
         *
         * @param cause The {@link InterruptedException}.
         */
        CallAndWaitInterruptedException(final Throwable cause) {
            super("interrupted while waiting for the Swing event dispatch thread", cause);
        }
    }
}
