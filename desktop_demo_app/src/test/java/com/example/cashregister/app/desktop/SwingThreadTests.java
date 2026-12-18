package com.example.cashregister.app.desktop;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.core.Is.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link SwingThread#callAndWait(java.util.function.Supplier)}; no Spring context is needed.
 */
public class SwingThreadTests {
    /**
     * The supplier runs on the Swing event dispatch thread, and its result is returned.
     */
    @Test
    public void callAndWait_runsOnSwingThread_test() {
        final Boolean onSwingThread = SwingThread.callAndWait(() -> {
            return SwingUtilities.isEventDispatchThread();
        });
        MatcherAssert.assertThat(onSwingThread, is(true));
    }

    /**
     * Called on the event dispatch thread already, the supplier runs directly; {@code invokeAndWait} would throw
     * there.
     *
     * @throws InterruptedException Not expected; the test fails if it is thrown.
     * @throws InvocationTargetException Not expected; the test fails if it is thrown.
     */
    @Test
    public void callAndWait_onSwingThreadAlready_test() throws InterruptedException, InvocationTargetException {
        final AtomicReference<String> result = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            final String value = SwingThread.callAndWait(() -> {
                return "direct";
            });
            result.set(value);
        });
        MatcherAssert.assertThat(result.get(), is("direct"));
    }

    /**
     * An {@link Error} from the supplier reaches the caller unchanged.
     */
    @Test
    public void callAndWait_errorPassesThrough_test() {
        assertThrows(MockError.class, () -> {
            SwingThread.callAndWait(() -> {
                throw new MockError();
            });
        });
    }

    /**
     * If the waiting thread is interrupted, a {@link SwingThread.CallAndWaitInterruptedException} is thrown, and the
     * thread's interrupt flag is set again.
     */
    @Test
    public void callAndWait_CallAndWaitInterruptedException_test() {
        Thread.currentThread().interrupt();
        assertThrows(SwingThread.CallAndWaitInterruptedException.class, () -> {
            SwingThread.callAndWait(() -> {
                return null;
            });
        });
        final boolean interrupted = Thread.interrupted();
        MatcherAssert.assertThat(interrupted, is(true));
    }

    /**
     * A supplier still queued when its caller is interrupted never runs. The EDT is first kept busy by a task that
     * waits on a latch, so the supplier is certainly still queued when the caller gives up; the latch is then
     * released, and an empty task run after the supplier's place in the queue shows that the queue was worked through.
     *
     * @throws InterruptedException When the test thread is interrupted while waiting for the EDT.
     * @throws InvocationTargetException When the empty task fails; not expected.
     */
    @Test
    public void callAndWait_interrupted_queuedSupplierNotRun_test()
            throws InterruptedException, InvocationTargetException {
        final CountDownLatch releaseSwingThread = new CountDownLatch(1);
        final AtomicBoolean supplierRan = new AtomicBoolean(false);
        SwingUtilities.invokeLater(() -> {
            try {
                releaseSwingThread.await(10, TimeUnit.SECONDS);
            }
            catch (final InterruptedException _) {
                Thread.currentThread().interrupt();
            }
        });
        try {
            Thread.currentThread().interrupt();
            assertThrows(SwingThread.CallAndWaitInterruptedException.class, () -> {
                SwingThread.callAndWait(() -> {
                    supplierRan.set(true);
                    return null;
                });
            });
            /* clear the flag set again by callAndWait, so the waits below work */
            Thread.interrupted();
        }
        finally {
            releaseSwingThread.countDown();
        }
        SwingUtilities.invokeAndWait(() -> {
        });

        MatcherAssert.assertThat(supplierRan.get(), is(false));
    }

    /**
     * Thrown by a supplier in place of a real error.
     */
    private static final class MockError extends Error {
        private static final long serialVersionUID = 1L;
    }
}
