package com.example.cashregister.app.repl;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.shell.core.command.annotation.Command;

import java.lang.reflect.Method;

import static org.hamcrest.Matchers.arrayContaining;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Tests of {@link CompleteRepl} that need no Spring context; the REPL's runs are tested over scripted input, e.g. by
 * {@code ReplRunnerUseDefaultsInputTests}.
 */
public class CompleteReplTests {
    /**
     * Spring Shell registers commands by finding {@link Command}-annotated methods on beans, so the {@code repl}
     * command exists only as long as this annotation is present and named correctly.
     *
     * @throws NoSuchMethodException Not expected; the test fails if {@code CompleteRepl} has no public {@code repl()}.
     */
    @Test
    public void repl_isSpringShellCommand_test() throws NoSuchMethodException {
        final Method replMethod = CompleteRepl.class.getMethod("repl");
        final Command command = replMethod.getAnnotation(Command.class);
        MatcherAssert.assertThat(command, notNullValue());
        MatcherAssert.assertThat(command.name(), arrayContaining("repl"));
    }
}
