package com.example.cashregister.app.repl;

import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.calc.CalculateChangeWorkflowRunner;
import com.example.cashregister.core.calc.ChangeCalculatorBase;
import com.example.cashregister.core.input.InputParserBase;
import com.example.cashregister.core.output.OutputModelMapper;
import com.example.cashregister.core.output.ResultOutput;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.CompoundExceptionBase;
import com.example.cashregister.core.shared.mappers.ObjectMapperConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Calculates the change for the values entered in the REPL and prints it, or throws for an unsuccessful result so the
 * REPL reports its reasons. The values go through the same workflow as a file's rows
 * ({@link CalculateChangeWorkflowRunner}), with {@link InputParserReplState} as the parser, so the same checks and
 * calculators apply.
 */
@Component(ReplWorkflowRunner.QUALIFIER)
class ReplWorkflowRunner {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.repl.ReplWorkflowRunner";
    /**
     * The line above and below a successful result, so it stands out from the prompts around it.
     */
    private static final String RESULT_SEPARATOR = "---";
    /**
     * The label of the line that names the output locale of a successful result.
     */
    private static final String OUTPUT_LOCALE_LABEL = " Output locale: ";
    /**
     * The start of the line that holds a successful result, as JSON.
     */
    private static final String OK_PREFIX = " OK: ";
    /**
     * See {@link ReplInputOutput}.
     */
    private final ReplInputOutput replInputOutput;
    /**
     * See {@link CalculateChangeWorkflowRunner}.
     */
    private final CalculateChangeWorkflowRunner calculateChangeWorkflowRunner;
    /**
     * See {@link ReplState}.
     */
    private final ReplState replState;
    /**
     * See {@link InputParserReplState}.
     */
    private final InputParserReplState inputParserReplState;
    /**
     * See {@link OutputModelMapper}.
     */
    private final OutputModelMapper outputModelMapper;
    /**
     * The JSON object mapper, see {@link ObjectMapperConfig#jsonObjectMapper()}; a successful result's
     * {@link ResultOutput} is printed with it.
     */
    private final ObjectMapper jsonObjectMapper;

    /**
     * Autowired constructor.
     *
     * @param calculateChangeWorkflowRunner See {@link CalculateChangeWorkflowRunner}.
     * @param outputModelMapper See {@link OutputModelMapper}.
     * @param inputParserReplState See {@link InputParserReplState}.
     * @param jsonObjectMapper See {@link ObjectMapperConfig#jsonObjectMapper()}.
     * @param replInputOutput See {@link ReplInputOutput}.
     * @param replState See {@link ReplState}.
     */
    @Autowired
    ReplWorkflowRunner(
            final CalculateChangeWorkflowRunner calculateChangeWorkflowRunner,
            final OutputModelMapper outputModelMapper,
            final InputParserReplState inputParserReplState,
            @Qualifier(ObjectMapperConfig.JSON_OBJECT_MAPPER_QUALIFIER) final ObjectMapper jsonObjectMapper,
            final ReplInputOutput replInputOutput,
            final ReplState replState) {
        this.calculateChangeWorkflowRunner = calculateChangeWorkflowRunner;
        this.outputModelMapper = outputModelMapper;
        this.inputParserReplState = inputParserReplState;
        this.jsonObjectMapper = jsonObjectMapper;
        this.replInputOutput = replInputOutput;
        this.replState = replState;
    }

    /**
     * Runs the calculate change workflow with the current owed, tendered, and calculator value in the REPL state.
     *
     * @see CalculateChangeWorkflowRunner#runWorkflow(Object, InputParserBase, ChangeCalculatorBase)
     */
    void runWorkflow() {
        final ChangeCalculatorBase changeCalculator = this.replState.getChangeCalculator();
        final List<CalculateChangeResult> resultList = this.calculateChangeWorkflowRunner.runWorkflow(
                this.replState,
                this.inputParserReplState,
                changeCalculator);
        /* the REPL state is parsed into one set of args, so there is one result */
        final CalculateChangeResult result = resultList.getFirst();
        this.printResultOrThrow(result);
    }

    /**
     * Prints a successful result; throws for an unsuccessful one, which {@link CompleteRepl#runUntilExit()} reports
     * before starting again. E.g.:
     * <pre>
     * ---
     *  Output locale: en-US
     *  OK: {
     *   "id" : "06a0cbf5-6910-4517-a319-a71ef6d7196e",
     *   "calculator" : "FEWEST",
     *   "owed" : "$4.35 (USD)",
     *   "tendered" : "$5.00 (USD)",
     *   "change" : "$0.65 (USD)",
     *   "pieces" : [ ... ],
     *   "errors" : [ ]
     * }
     * ---
     * </pre>
     * The output locale is read once and used both for the {@code Output locale:} line and to format the values of
     * the result, so the two always match; see {@link OutputModelMapper}.
     *
     * @param result The result to print.
     *
     * @throws UnsuccessfulResultException When the result is unsuccessful; its cause is a
     * {@link PrintResultOrThrowCompoundException} which contains the result's exceptions.
     * @throws tools.jackson.core.JacksonException When the result's output cannot be written as JSON; unchecked in
     * Jackson 3, and not expected in practice.
     */
    private void printResultOrThrow(final CalculateChangeResult result) {
        if (result.isNotSuccessful()) {
            final List<Throwable> resultExceptionList = result.getOutputResultExceptionList();
            final PrintResultOrThrowCompoundException compoundException =
                    new PrintResultOrThrowCompoundException(resultExceptionList);
            throw new UnsuccessfulResultException(compoundException);
        }

        final Locale outputLocale = this.replState.getOutputLocale();
        final ResultOutput resultOutput = this.outputModelMapper.mapToResultOutput(result, outputLocale);
        final ObjectWriter objectWriter = this.jsonObjectMapper.writerWithDefaultPrettyPrinter();
        final String jsonResultOutput = objectWriter.writeValueAsString(resultOutput);

        this.replInputOutput.writeLine(RESULT_SEPARATOR);
        this.replInputOutput.write(OUTPUT_LOCALE_LABEL);
        this.replInputOutput.writeLine(outputLocale.toLanguageTag());
        this.replInputOutput.write(OK_PREFIX);
        this.replInputOutput.writeLine(jsonResultOutput);
        this.replInputOutput.writeLine(RESULT_SEPARATOR);
        this.replInputOutput.flush();
    }

    /**
     * Thrown by {@link #printResultOrThrow(CalculateChangeResult)} when the result is unsuccessful, e.g. the owed
     * value is more than the tendered value.
     */
    static final class UnsuccessfulResultException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception.
         *
         * @param cause Why the result was unsuccessful: a {@link PrintResultOrThrowCompoundException} holding all of
         * the result's exceptions.
         */
        UnsuccessfulResultException(final Throwable cause) {
            super("calculate change result was unsuccessful", cause);
        }
    }

    /**
     * Created by {@link #printResultOrThrow(CalculateChangeResult)} as the cause of an
     * {@link UnsuccessfulResultException}, holding the exceptions of the result.
     */
    static final class PrintResultOrThrowCompoundException extends CompoundExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception.
         *
         * @param throwableCollection Every exception of the unsuccessful result.
         */
        PrintResultOrThrowCompoundException(final Collection<Throwable> throwableCollection) {
            super(throwableCollection);
        }
    }
}
