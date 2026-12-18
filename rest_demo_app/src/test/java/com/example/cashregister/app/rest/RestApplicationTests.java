package com.example.cashregister.app.rest;

import com.example.cashregister.core.shared.io.NativeEncoding;
import com.example.cashregister.core.shared.test.MainContextCapture;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Runs the real {@link RestApplication#main(String...)}, the way {@code java -jar rest_demo_app.jar} does, instead of
 * starting a test context: this checks the actual startup, e.g. the UTF-8 check and the component scan.
 * <p>
 * It runs without a web server ({@code --spring.main.web-application-type=none}), since a web server started by
 * {@code main} would listen on the fixed port 8080; {@code RestApplicationServerTests} starts a real server on a free
 * port in a test context instead.
 * <p>
 * {@code main} does not return the context it starts, so the test runs it through {@link MainContextCapture}, which
 * keeps the context once it has started, and closes it afterwards.
 * <p>
 * The test first checks the encoding itself with {@link NativeEncoding#requireUtf8()}, which throws, so on a machine
 * whose encoding is not UTF-8 (e.g. under {@code LANG=C}) it fails with the reason; {@code main} would otherwise call
 * the real {@code System.exit(1)}, which ends the test JVM, so Gradle reports a crashed test executor and the remaining
 * tests of that JVM do not run.
 */
public class RestApplicationTests {
    /**
     * The standard output before the test replaced it.
     */
    private final PrintStream originalOut = System.out;
    /**
     * Keeps the context {@code main} starts, and closes it after the test.
     */
    private final MainContextCapture mainContextCapture = new MainContextCapture();

    /**
     * Puts back the standard output, and closes the context {@code main} started, if any.
     */
    @AfterEach
    public void after() {
        System.setOut(this.originalOut);
        this.mainContextCapture.close();
    }

    /**
     * {@code main} starts the application, which prints the Spring Boot banner, and returns with the context running.
     * The timeout turns a hang into a failure.
     */
    @Test
    public void main_withoutWebServer_test() {
        NativeEncoding.requireUtf8();
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        System.setOut(new PrintStream(output, true, StandardCharsets.UTF_8));

        assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
            this.mainContextCapture.runMain(() -> {
                RestApplication.main("--spring.main.web-application-type=none");
            });
        });

        final String printed = output.toString(StandardCharsets.UTF_8);
        MatcherAssert.assertThat(printed, containsString(":: Spring Boot ::"));
        final Optional<ConfigurableApplicationContext> startedContext = this.mainContextCapture.findStartedContext();
        MatcherAssert.assertThat(startedContext.isPresent(), equalTo(true));
        final ConfigurableApplicationContext context = startedContext.get();
        MatcherAssert.assertThat(context.isActive(), equalTo(true));
    }
}
