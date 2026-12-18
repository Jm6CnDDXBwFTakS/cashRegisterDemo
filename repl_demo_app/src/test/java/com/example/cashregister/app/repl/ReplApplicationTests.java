package com.example.cashregister.app.repl;

import com.example.cashregister.core.shared.io.NativeEncoding;
import com.example.cashregister.core.shared.test.MainContextCapture;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.shell.core.ShellRunner;
import org.springframework.shell.core.command.Command;
import org.springframework.shell.core.command.CommandRegistry;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.empty;
import static org.hamcrest.core.Is.is;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNot.not;
import static org.hamcrest.core.IsNull.notNullValue;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Runs the real {@link ReplApplication#main(String...)}, the way {@code java -jar repl_demo_app.jar} does, instead of
 * starting a test context: this checks the actual startup, e.g. that the application starts without a web server
 * ({@code WebApplicationType.NONE}) and that the shell comes up: its runner is there, and its command registry has the
 * {@code repl} command.
 * <p>
 * The test JVM has no terminal, and without one the shell does not read commands at all (not even piped ones, e.g.
 * {@code printf 'repl\n' | java -jar repl_demo_app.jar}); it ends at once, so {@code main} returns, just like running
 * the jar with {@code < /dev/null}. The REPL itself is tested through its beans, e.g. {@code ReplRunnerBadInputTests}.
 * <p>
 * {@code main} does not return the context it starts, so the test runs it through {@link MainContextCapture}, which
 * keeps the context once it has started, and closes it afterwards; otherwise the context, with its scanner on the
 * replaced standard input, would stay open until the test JVM ends.
 * <p>
 * The test first checks the encoding itself with {@link NativeEncoding#requireUtf8()}, which throws, so on a machine
 * whose encoding is not UTF-8 (e.g. under {@code LANG=C}) it fails with the reason; {@code main} would otherwise call
 * the real {@code System.exit(1)}, which ends the test JVM, so Gradle reports a crashed test executor and the remaining
 * tests of that JVM do not run.
 */
public class ReplApplicationTests {
    /**
     * The standard input before the test replaced it.
     */
    private final InputStream originalIn = System.in;
    /**
     * The standard output before the test replaced it.
     */
    private final PrintStream originalOut = System.out;
    /**
     * Keeps the context {@code main} starts, and closes it after the test.
     */
    private final MainContextCapture mainContextCapture = new MainContextCapture();

    /**
     * Puts back the standard input and output, and closes the context {@code main} started, if any.
     */
    @AfterEach
    public void after() {
        System.setIn(this.originalIn);
        System.setOut(this.originalOut);
        this.mainContextCapture.close();
    }

    /**
     * {@code main} starts the application, which prints the Spring Boot banner, and returns; the context it started is
     * not a web application context, and has a {@link ShellRunner} and the {@code repl} command. The timeout turns a
     * hang, e.g. a shell that waits for input forever, into a failure.
     * <p>
     * Why the context class shows there is no web server: for {@code WebApplicationType.NONE} Spring Boot creates a
     * plain {@link AnnotationConfigApplicationContext}, while a servlet or reactive application gets a web server
     * application context, which is a {@code GenericWebApplicationContext} or
     * {@code GenericReactiveWebApplicationContext}, not an {@code AnnotationConfigApplicationContext}.
     * {@code GenericWebApplicationContext} cannot be named here: this module does not depend on spring-web, where it
     * lives.
     */
    @Test
    public void main_emptyInput_test() {
        NativeEncoding.requireUtf8();
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        System.setIn(new ByteArrayInputStream(new byte[0]));
        System.setOut(new PrintStream(output, true, StandardCharsets.UTF_8));

        assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
            this.mainContextCapture.runMain(() -> {
                ReplApplication.main();
            });
        });

        final String printed = output.toString(StandardCharsets.UTF_8);
        MatcherAssert.assertThat(printed, containsString(":: Spring Boot ::"));
        final Optional<ConfigurableApplicationContext> startedContext = this.mainContextCapture.findStartedContext();
        MatcherAssert.assertThat(startedContext.isPresent(), is(true));
        final ConfigurableApplicationContext context = startedContext.get();
        MatcherAssert.assertThat(context, instanceOf(AnnotationConfigApplicationContext.class));
        final Map<String, ShellRunner> shellRunners = context.getBeansOfType(ShellRunner.class);
        MatcherAssert.assertThat(shellRunners.values(), not(empty()));
        final CommandRegistry commandRegistry = context.getBean(CommandRegistry.class);
        final Command replCommand = commandRegistry.getCommandByName("repl");
        MatcherAssert.assertThat(replCommand, notNullValue());
    }
}
