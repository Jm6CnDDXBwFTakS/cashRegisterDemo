package com.example.cashregister.core.calc;

import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.input.InputParserBase;
import com.example.cashregister.core.input.InputTranslatorBase;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Runs the change workflow: translate the input, parse it into args, calculate each args' change. See the
 * {@linkplain com.example.cashregister.core.calc package description} for the steps. Example:
 * {@code runWorkflow("input.json", filenameTranslator, jsonParser, fewestCalculator)} reads a JSON file and gives
 * one result per row.
 * <p>
 * Every method checks its own arguments for {@code null} (the translator, parser and calculator, and the list of
 * args) before any work. A {@code null} one is the calling code's mistake, not invalid
 * input, so checking first keeps it from being reported as the user's fault and opens no input for nothing: with a
 * {@code null} calculator, a missing input file gives {@link ChangeCalculatorNullException}, not the translator's
 * exception. The input and each args are checked by the step that uses them.
 * <p>
 * The arguments come in the order of the steps, so the calculator, the last step, is always the last argument.
 */
@Component(CalculateChangeWorkflowRunner.QUALIFIER)
public final class CalculateChangeWorkflowRunner {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.calc.CalculateChangeWorkflowRunner";

    /**
     * Creates the one instance; only Spring calls it.
     */
    private CalculateChangeWorkflowRunner() {
    }

    /**
     * Runs a calculate change workflow.
     *
     * @param input The input, e.g. a file name or resource name; anything {@code inputTranslator} accepts.
     * @param inputTranslator Turns {@code input} into what {@code inputParser} reads, e.g. a file name into an
     * {@code InputStream}.
     * @param inputParser Parses the translation into calculate change args.
     * @param changeCalculator Calculates the change for each args.
     * @param <TInput> The input type, e.g. {@code String}.
     * @param <TTranslation> The type the translator gives and the parser reads, e.g. {@code InputStream}; inferred
     * from the arguments.
     *
     * @return The results of the change calculation.
     *
     * @throws InputTranslatorNullException When {@code inputTranslator} is null.
     * @throws InputParserNullException When {@code inputParser} is null, checked before the input is translated.
     * @throws ChangeCalculatorNullException When {@code changeCalculator} is null, checked before the input is
     * translated.
     */
    public <TInput, TTranslation> List<CalculateChangeResult> runWorkflow(
            final TInput input,
            final InputTranslatorBase<TInput, TTranslation> inputTranslator,
            final InputParserBase<TTranslation> inputParser,
            final ChangeCalculatorBase changeCalculator) {
        if (inputTranslator == null) {
            throw new InputTranslatorNullException();
        }
        this.checkInputParser(inputParser);
        this.checkChangeCalculator(changeCalculator);
        final TTranslation translation = inputTranslator.translate(input);
        return this.runWorkflow(translation, inputParser, changeCalculator);
    }

    /**
     * Runs a calculate change workflow on input the parser reads as it is, so no translation is needed, e.g. an
     * {@code InputStream} for the JSON parser.
     *
     * @param input The input, passed to the parser as it is.
     * @param inputParser The input parser, per {@link #runWorkflow(Object, InputTranslatorBase, InputParserBase,
     * ChangeCalculatorBase)}.
     * @param changeCalculator The change calculator, per {@link #runWorkflow(Object, InputTranslatorBase,
     * InputParserBase, ChangeCalculatorBase)}.
     * @param <TInput> The input type, which the parser reads.
     *
     * @return The results of the change calculation.
     *
     * @throws InputParserNullException When {@code inputParser} is null.
     * @throws ChangeCalculatorNullException When {@code changeCalculator} is null, checked before the input is parsed.
     */
    public <TInput> List<CalculateChangeResult> runWorkflow(
            final TInput input,
            final InputParserBase<TInput> inputParser,
            final ChangeCalculatorBase changeCalculator) {
        this.checkInputParser(inputParser);
        this.checkChangeCalculator(changeCalculator);
        final List<CalculateChangeArgs> inputArgsList = inputParser.parse(input);
        return this.runWorkflowOnArgs(inputArgsList, changeCalculator);
    }

    /**
     * Runs the last step of the workflow on args already parsed: passes them to the change calculator. Example: a test
     * that builds its args directly, with no input to parse.
     * <p>
     * The null checks come before the empty check, per the class description: an empty list means the user's input
     * held no rows ({@link InputArgsListEmptyException} is invalid input), so a null calculator with an empty list
     * gives {@link ChangeCalculatorNullException}.
     *
     * @param inputArgsList The parsed args.
     * @param changeCalculator Calculates the change for each args.
     *
     * @return The results of the change calculation, one per args, in order.
     *
     * @throws InputArgsListNullException When {@code inputArgsList} is null.
     * @throws ChangeCalculatorNullException When {@code changeCalculator} is null.
     * @throws InputArgsListEmptyException When {@code inputArgsList} is empty.
     */
    public List<CalculateChangeResult> runWorkflowOnArgs(
            final List<CalculateChangeArgs> inputArgsList,
            final ChangeCalculatorBase changeCalculator) {
        if (inputArgsList == null) {
            throw new InputArgsListNullException();
        }
        this.checkChangeCalculator(changeCalculator);
        if (inputArgsList.isEmpty()) {
            throw new InputArgsListEmptyException();
        }
        return changeCalculator.calculate(inputArgsList);
    }

    /**
     * Checks that an input parser was given; shared by the methods that take one, so each checks it before doing any
     * work (see the class description).
     *
     * @param inputParser The input parser the caller gave; may be {@code null}, which is what this checks.
     *
     * @throws InputParserNullException When {@code inputParser} is null.
     */
    private void checkInputParser(final InputParserBase<?> inputParser) {
        if (inputParser == null) {
            throw new InputParserNullException();
        }
    }

    /**
     * Checks that a change calculator was given; shared by every method, so each checks it before doing any work (see
     * the class description).
     *
     * @param changeCalculator The change calculator the caller gave; may be {@code null}, which is what this checks.
     *
     * @throws ChangeCalculatorNullException When {@code changeCalculator} is null.
     */
    private void checkChangeCalculator(final ChangeCalculatorBase changeCalculator) {
        if (changeCalculator == null) {
            throw new ChangeCalculatorNullException();
        }
    }

    /**
     * Thrown by {@link #runWorkflow(Object, InputTranslatorBase, InputParserBase, ChangeCalculatorBase)} when the
     * input translator is {@code null}.
     */
    public static final class InputTranslatorNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        InputTranslatorNullException() {
            super("input translator must not be null");
        }
    }

    /**
     * Thrown by every {@code runWorkflow} method when the input parser is {@code null}.
     */
    public static final class InputParserNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        InputParserNullException() {
            super("input parser must not be null");
        }
    }

    /**
     * Thrown by every method when the change calculator is {@code null}.
     */
    public static final class ChangeCalculatorNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ChangeCalculatorNullException() {
            super("change calculator must not be null");
        }
    }

    /**
     * Thrown by {@link #runWorkflowOnArgs(List, ChangeCalculatorBase)} when the list is {@code null}.
     */
    public static final class InputArgsListNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        InputArgsListNullException() {
            super("input args list must not be null");
        }
    }

    /**
     * Thrown by {@link #runWorkflowOnArgs(List, ChangeCalculatorBase)} when the list is empty, so also by the
     * {@code runWorkflow} methods for input with no rows. Invalid input, since the usual cause is input with no rows;
     * code that passes an empty list by mistake gets it too, as the two cannot be told apart here.
     */
    public static final class InputArgsListEmptyException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        InputArgsListEmptyException() {
            super("input args list must not be empty");
        }
    }
}
