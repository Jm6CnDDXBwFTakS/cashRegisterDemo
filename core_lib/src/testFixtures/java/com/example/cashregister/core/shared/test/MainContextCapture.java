package com.example.cashregister.core.shared.test;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringApplicationRunListener;
import org.springframework.context.ConfigurableApplicationContext;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Keeps the Spring context that an application's {@code main} method starts, so a test can check it and then close
 * it; for the tests that run the real {@code main}, the way {@code java -jar} does, rather than a test context.
 * <p>
 * Why: {@code main} does not return the context it starts, so this runs it inside
 * {@link SpringApplication#withHook(org.springframework.boot.SpringApplicationHook, Runnable)}, whose listener keeps
 * the context once it has started. Without {@link #close()}, the context would stay open until the test JVM ended, and
 * its shutdown hook would race the coverage agent's own. Example:
 * <pre>{@code
 * private final MainContextCapture mainContextCapture = new MainContextCapture();
 *
 * @AfterEach
 * public void after() {
 *     this.mainContextCapture.close();
 * }
 *
 * @Test
 * public void main_test() {
 *     assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
 *         this.mainContextCapture.runMain(() -> {
 *             RestApplication.main("--spring.main.web-application-type=none");
 *         });
 *     });
 *     final Optional<ConfigurableApplicationContext> context = this.mainContextCapture.findStartedContext();
 *     ...
 * }
 * }</pre>
 * The timeout belongs to the test, not here: it turns a hang into a failure, and a test may pick its own.
 */
public final class MainContextCapture implements AutoCloseable {
    /**
     * The context {@code main} started; empty until it starts one, and again once {@link #close()} has closed it.
     */
    private final AtomicReference<ConfigurableApplicationContext> startedContext = new AtomicReference<>();
    /**
     * Set by {@link #close()}, so a context that {@code main} starts only after that, e.g. on a thread
     * {@code assertTimeoutPreemptively} gave up on, is closed by the listener as soon as it starts; otherwise nothing
     * would close it.
     */
    private final AtomicBoolean closed = new AtomicBoolean(false);

    /**
     * Runs {@code main}, keeping the context it starts; see the class comment.
     *
     * @param main Calls the application's {@code main} method, e.g. {@code () -> { ReplApplication.main(); }}.
     */
    public void runMain(final Runnable main) {
        final SpringApplicationRunListener contextKeeper = new SpringApplicationRunListener() {
            @Override
            public void started(final ConfigurableApplicationContext context, final Duration timeTaken) {
                MainContextCapture.this.startedContext.set(context);
                if (MainContextCapture.this.closed.get()) {
                    MainContextCapture.this.closeStartedContext();
                }
            }
        };
        SpringApplication.withHook(
                (final SpringApplication _) -> {
                    return contextKeeper;
                },
                main);
    }

    /**
     * Returns the context {@code main} started.
     *
     * @return The context; empty when {@code main} has not started one, or it was closed.
     */
    public Optional<ConfigurableApplicationContext> findStartedContext() {
        final ConfigurableApplicationContext context = this.startedContext.get();
        return Optional.ofNullable(context);
    }

    /**
     * Closes the context {@code main} started, if any, and makes the listener close one that starts later.
     */
    @Override
    public void close() {
        this.closed.set(true);
        this.closeStartedContext();
    }

    /**
     * Closes the context {@code main} started, if any, once: the reference is cleared as it is taken, and a second
     * close of a context does nothing anyway.
     * <p>
     * Why it is safe however {@link #close()} and a late start interleave: {@code close} sets {@link #closed} before
     * it takes the context, and the listener stores the context before it reads the flag, so at least one of them
     * sees the other's step and closes it.
     */
    private void closeStartedContext() {
        final ConfigurableApplicationContext context = this.startedContext.getAndSet(null);
        if (context != null) {
            context.close();
        }
    }
}
