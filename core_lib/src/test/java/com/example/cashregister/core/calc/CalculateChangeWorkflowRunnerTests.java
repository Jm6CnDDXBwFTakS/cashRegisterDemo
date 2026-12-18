package com.example.cashregister.core.calc;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.input.InputParserPassThroughSingle;
import com.example.cashregister.core.input.InputStreamTranslatorFilename;
import com.example.cashregister.core.input.InputTranslatorPassThroughSingle;
import com.example.cashregister.core.input.JsonInputParser;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_NICKEL_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNot.not;
import static org.hamcrest.core.IsNull.notNullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link CalculateChangeWorkflowRunner}: running the workflow with the pass-through translator and parser and
 * {@link ChangeCalculatorFewest}, and the exceptions for missing or empty arguments. The happy-path input is owed one
 * US penny, tendered one US nickel. The tests of which check comes first use input that would fail later on its own:
 * a blank filename for {@link InputStreamTranslatorFilename}, input that is not JSON for {@link JsonInputParser}, or
 * intentionally invalid arguments.
 * <p>
 * Each exception test also checks whether the exception is an {@link InvalidInputExceptionBase}, because that base
 * class, not the concrete class, is what says whose fault the failure is. A missing (null) argument is the calling
 * code's mistake, so not invalid input; an empty list of arguments means the user's input held no rows, so it is.
 */
@SpringBootTest(classes = TestConfig.class)
public class CalculateChangeWorkflowRunnerTests {
    private static final CalculateChangeArgs INPUT_ARGS;

    static {
        INPUT_ARGS = CalculateChangeArgs.builder()
                .owed(USD_PENNY_VALUE)
                .tendered(USD_NICKEL_VALUE)
                .build()
                ;
    }

    @Autowired
    private CalculateChangeWorkflowRunner workflowRunner;
    @Autowired
    private InputTranslatorPassThroughSingle inputTranslatorPassThroughSingle;
    @Autowired
    private InputParserPassThroughSingle inputParserPassThroughSingle;
    @Autowired
    private ChangeCalculatorFewest changeCalculatorFewest;
    @Autowired
    private InputStreamTranslatorFilename inputStreamTranslatorFilename;
    @Autowired
    private JsonInputParser jsonInputParser;

    /**
     * Running the whole workflow on one set of arguments yields a list of exactly one successful result.
     */
    @Test
    public void runWorkflow_test() {
        final List<CalculateChangeResult> resultList =
                this.workflowRunner.runWorkflow(
                        INPUT_ARGS,
                        this.inputTranslatorPassThroughSingle,
                        this.inputParserPassThroughSingle,
                        this.changeCalculatorFewest);
        MatcherAssert.assertThat(resultList, notNullValue());
        MatcherAssert.assertThat(resultList, hasSize(1));
        MatcherAssert.assertThat(resultList.get(0).isSuccessful(), equalTo(true));
    }

    /**
     * Running the last step on a list of one set of arguments yields one successful result.
     */
    @Test
    public void runWorkflowOnArgs_test() {
        final List<CalculateChangeResult> resultList =
                this.workflowRunner.runWorkflowOnArgs(
                        List.of(INPUT_ARGS),
                        this.changeCalculatorFewest);
        MatcherAssert.assertThat(resultList, hasSize(1));
        MatcherAssert.assertThat(resultList.getFirst().isSuccessful(), equalTo(true));
    }

    /**
     * A null input translator is rejected with a {@link CalculateChangeWorkflowRunner.InputTranslatorNullException}.
     */
    @Test
    public void runWorkflow_InputTranslatorNullException_test() {
        final CalculateChangeWorkflowRunner.InputTranslatorNullException exception = assertThrows(
                CalculateChangeWorkflowRunner.InputTranslatorNullException.class, () -> {
                    this.workflowRunner.runWorkflow(
                            INPUT_ARGS,
                            null,
                            this.inputParserPassThroughSingle,
                            changeCalculatorFewest);
                });
        MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
        /* the message names what was null, the translator, not the input */
        MatcherAssert.assertThat(exception.getMessage(), equalTo("input translator must not be null"));
    }

    /**
     * A null input parser is rejected with a {@link CalculateChangeWorkflowRunner.InputParserNullException}.
     */
    @Test
    public void runWorkflow_InputParserNullException_test() {
        final CalculateChangeWorkflowRunner.InputParserNullException exception = assertThrows(
                CalculateChangeWorkflowRunner.InputParserNullException.class, () -> {
                    this.workflowRunner.runWorkflow(
                            INPUT_ARGS,
                            null,
                            changeCalculatorFewest);
                });
        MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
        MatcherAssert.assertThat(exception.getMessage(), equalTo("input parser must not be null"));
    }

    /**
     * A null list of arguments is rejected with an {@link CalculateChangeWorkflowRunner.InputArgsListNullException}.
     */
    @Test
    public void runWorkflowOnArgs_InputArgsListNullException_test() {
        final CalculateChangeWorkflowRunner.InputArgsListNullException exception = assertThrows(
                CalculateChangeWorkflowRunner.InputArgsListNullException.class, () -> {
                    this.workflowRunner.runWorkflowOnArgs(
                            null,
                            this.changeCalculatorFewest);
                });
        MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
    }

    /**
     * An empty list of arguments is rejected with an {@link
     * CalculateChangeWorkflowRunner.InputArgsListEmptyException}.
     */
    @Test
    public void runWorkflowOnArgs_InputArgsListEmptyException_test() {
        final CalculateChangeWorkflowRunner.InputArgsListEmptyException exception = assertThrows(
                CalculateChangeWorkflowRunner.InputArgsListEmptyException.class, () -> {
                    this.workflowRunner.runWorkflowOnArgs(
                            Collections.emptyList(),
                            this.changeCalculatorFewest);
                });
        MatcherAssert.assertThat(exception, instanceOf(InvalidInputExceptionBase.class));
    }

    /**
     * A null change calculator is rejected with a {@link CalculateChangeWorkflowRunner.ChangeCalculatorNullException},
     * even when the arguments themselves are intentionally invalid.
     */
    @Test
    public void runWorkflowOnArgs_ChangeCalculatorNullException_test() {
        final CalculateChangeWorkflowRunner.ChangeCalculatorNullException exception = assertThrows(
                CalculateChangeWorkflowRunner.ChangeCalculatorNullException.class, () -> {
                    final CalculateChangeArgs args = CalculateChangeArgs.createIntentionallyInvalidArgs();
                    this.workflowRunner.runWorkflowOnArgs(
                            Collections.singletonList(args),
                            null);
                });
        MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
    }

    /**
     * A null change calculator with an empty list is the calling code's mistake, so it is rejected with a {@link
     * CalculateChangeWorkflowRunner.ChangeCalculatorNullException}, which is not invalid input, rather than with the
     * empty list's {@link CalculateChangeWorkflowRunner.InputArgsListEmptyException}, which is.
     */
    @Test
    public void runWorkflowOnArgs_nullCalculatorAndEmptyList_ChangeCalculatorNullException_test() {
        final CalculateChangeWorkflowRunner.ChangeCalculatorNullException exception = assertThrows(
                CalculateChangeWorkflowRunner.ChangeCalculatorNullException.class, () -> {
                    this.workflowRunner.runWorkflowOnArgs(
                            Collections.emptyList(),
                            null);
                });
        MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
    }

    /**
     * A null parser is checked before the input is translated, so a blank filename, which the translator would reject
     * as invalid input, still gives the calling code's {@link CalculateChangeWorkflowRunner.InputParserNullException}.
     */
    @Test
    public void runWorkflow_nullParserBeforeTranslate_InputParserNullException_test() {
        final CalculateChangeWorkflowRunner.InputParserNullException exception = assertThrows(
                CalculateChangeWorkflowRunner.InputParserNullException.class, () -> {
                    this.workflowRunner.runWorkflow(
                            "",
                            this.inputStreamTranslatorFilename,
                            null,
                            this.changeCalculatorFewest);
                });
        MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
    }

    /**
     * A null change calculator is checked before the input is translated, so a blank filename, which the translator
     * would reject as invalid input, still gives the calling code's
     * {@link CalculateChangeWorkflowRunner.ChangeCalculatorNullException}.
     */
    @Test
    public void runWorkflow_nullCalculatorBeforeTranslate_ChangeCalculatorNullException_test() {
        final CalculateChangeWorkflowRunner.ChangeCalculatorNullException exception = assertThrows(
                CalculateChangeWorkflowRunner.ChangeCalculatorNullException.class, () -> {
                    this.workflowRunner.runWorkflow(
                            "",
                            this.inputStreamTranslatorFilename,
                            this.jsonInputParser,
                            null);
                });
        MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
    }

    /**
     * A null change calculator is checked before the input is parsed, so input that is not JSON, which the parser
     * would reject as invalid input, still gives the calling code's
     * {@link CalculateChangeWorkflowRunner.ChangeCalculatorNullException}.
     */
    @Test
    public void runWorkflow_nullCalculatorBeforeParse_ChangeCalculatorNullException_test() {
        final byte[] notJson = "not json".getBytes(StandardCharsets.UTF_8);
        final CalculateChangeWorkflowRunner.ChangeCalculatorNullException exception = assertThrows(
                CalculateChangeWorkflowRunner.ChangeCalculatorNullException.class, () -> {
                    this.workflowRunner.runWorkflow(
                            new ByteArrayInputStream(notJson),
                            this.jsonInputParser,
                            null);
                });
        MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
    }
}
