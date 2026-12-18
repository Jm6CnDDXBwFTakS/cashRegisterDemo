package com.example.cashregister.app.rest;

import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.calc.CalculateChangeWorkflowRunner;
import com.example.cashregister.core.calc.ChangeCalculatorBase;
import com.example.cashregister.core.calc.ChangeCalculatorFewest;
import com.example.cashregister.core.calc.ChangeCalculatorRegistry;
import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.input.JsonInputParser;
import com.example.cashregister.core.output.CalculateChangeResultsWriter;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.InputStream;
import java.io.StringWriter;
import java.util.IllformedLocaleException;
import java.util.List;
import java.util.Locale;

/**
 * The REST endpoint that calculates change: {@code POST /api/change}.
 * <p>
 * The concept: this class only adapts HTTP to the workflow the JSON input files go through, so files and requests get
 * the same checks and the same answers. The request body is parsed by {@link JsonInputParser}, the change is calculated
 * by {@link CalculateChangeWorkflowRunner}, and the results are written by {@link CalculateChangeResultsWriter}; so the
 * request and response use the JSON input and output file formats (see the README, "JSON file formats"), and the same
 * input limits apply (e.g. at most 1 MiB and 10,000 rows by default, see {@link CashRegisterProperties}).
 * <p>
 * Example, with the default port:
 * <pre>{@code
 * curl -X POST 'http://127.0.0.1:8080/api/change?calculator=MOST&outputLocale=fr-FR' \
 *      -H 'Content-Type: application/json' \
 *      -d '{"currency":"EUR","inputLocale":"fr-FR","owedAndTenderedList":[{"owed":"3,00","tendered":"5,50"}]}'
 * }</pre>
 * <p>
 * Answers: 200 with one result per row (a bad row, e.g. less tendered than owed, is reported in its result and does not
 * fail the request); 400 when the request as a whole is invalid input and 500 when the application fails, see
 * {@link ChangeExceptionHandler}; 403 from {@link LoopbackHostFilter} for a non-loopback {@code Host}; and 405, 406 and
 * 415 from Spring MVC itself, for a method other than POST or OPTIONS, an {@code Accept} header that rules out JSON,
 * and a body not sent as {@code application/json}. (TRACE is the exception: the embedded Tomcat server rejects it with
 * 405 before the application's filters, {@link LoopbackHostFilter} included, and controllers run, whatever the
 * {@code Host}; Spring Boot's error page then writes its default error body, not problem details.) The
 * {@code @ApiResponse} annotations of {@link ChangeApi}, the OpenAPI documentation this class implements, give each
 * answer's details, except 405 and 406, which the OpenAPI description leaves out since it lists the answers to a JSON
 * POST.
 */
@RestController
@RequestMapping(path = ChangeController.BASE_PATH)
class ChangeController implements ChangeApi {
    /**
     * The path all endpoints of this controller start with.
     */
    static final String BASE_PATH = "/api";
    /**
     * The path of the change endpoint, below {@link #BASE_PATH}.
     */
    static final String CHANGE_PATH = "/change";
    /**
     * The query parameter that names the change calculator, e.g. {@code calculator=MOST}.
     */
    static final String CALCULATOR_PARAMETER = "calculator";
    /**
     * The query parameter that gives the output locale as an IETF BCP 47 language tag, e.g. {@code outputLocale=fr-FR}.
     */
    static final String OUTPUT_LOCALE_PARAMETER = "outputLocale";

    /**
     * Runs the workflow: parse, then calculate.
     */
    private final CalculateChangeWorkflowRunner workflowRunner;
    /**
     * Parses the request body, the JSON input format.
     */
    private final JsonInputParser inputParser;
    /**
     * Finds the change calculator by its name.
     */
    private final ChangeCalculatorRegistry changeCalculatorRegistry;
    /**
     * Creates the writer that writes the results as the JSON output format.
     */
    private final CalculateChangeResultsWriter.Factory resultsWriterFactory;
    /**
     * Supplies the default output locale, used when the request names none.
     */
    private final CashRegisterProperties cashRegisterProperties;

    /**
     * Autowired constructor.
     *
     * @param workflowRunner See {@link CalculateChangeWorkflowRunner}.
     * @param inputParser See {@link JsonInputParser}.
     * @param changeCalculatorRegistry See {@link ChangeCalculatorRegistry}.
     * @param resultsWriterFactory See {@link CalculateChangeResultsWriter.Factory}.
     * @param cashRegisterProperties See {@link CashRegisterProperties}.
     */
    @Autowired
    ChangeController(
            final CalculateChangeWorkflowRunner workflowRunner,
            final JsonInputParser inputParser,
            final ChangeCalculatorRegistry changeCalculatorRegistry,
            final CalculateChangeResultsWriter.Factory resultsWriterFactory,
            final CashRegisterProperties cashRegisterProperties) {
        this.workflowRunner = workflowRunner;
        this.inputParser = inputParser;
        this.changeCalculatorRegistry = changeCalculatorRegistry;
        this.resultsWriterFactory = resultsWriterFactory;
        this.cashRegisterProperties = cashRegisterProperties;
    }

    /**
     * Calculates the change for every owed and tendered pair in the request body, and answers with the results.
     * <p>
     * The calculator and the output locale are checked before the body is read, so a bad parameter is reported
     * without parsing a possibly large body. The results are written to a {@link StringWriter} first, rather than
     * straight to the response, so a failure while writing still gets a whole error answer instead of half a JSON
     * document after a 200 status.
     *
     * @param calculatorName The change calculator's name, e.g. {@code MOST}; when absent, {@code FEWEST}.
     * @param outputLocaleLanguageTag The output locale as an IETF BCP 47 language tag, e.g. {@code fr-FR}; when absent,
     * the configured default output locale ({@link CashRegisterProperties#getOutputLocale()}). Any well-formed tag is
     * accepted, as in the properties file; one Java has no locale data for, e.g. {@code und}, formats like the root
     * locale.
     * @param requestBody The request body, in the JSON input format; closed by the parser once it is handed over, and
     * by the server otherwise, e.g. when the calculator name is unknown.
     *
     * @return 200 with the results, in the JSON output format, with values formatted for the output locale.
     *
     * @throws ChangeCalculatorRegistry.GetUnknownNameException When no calculator has that name; answered with 400.
     * @throws CalculatorBlankException When the calculator is given but blank; answered with 400.
     * @throws OutputLocaleBlankException When the output locale is given but blank; answered with 400.
     * @throws OutputLocaleIllformedException When the output locale is not a well-formed language tag; answered
     * with 400.
     */
    @PostMapping(
            path = CHANGE_PATH,
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Override
    public ResponseEntity<String> calculateChange(
            @RequestParam(name = CALCULATOR_PARAMETER, required = false)
            final String calculatorName,
            @RequestParam(name = OUTPUT_LOCALE_PARAMETER, required = false)
            final String outputLocaleLanguageTag,
            final InputStream requestBody) {
        final ChangeCalculatorBase changeCalculator = this.calculatorOf(calculatorName);
        final Locale outputLocale = this.outputLocaleOf(outputLocaleLanguageTag);

        final List<CalculateChangeResult> resultList =
                this.workflowRunner.runWorkflow(requestBody, this.inputParser, changeCalculator);

        final StringWriter responseBody = new StringWriter();
        final CalculateChangeResultsWriter resultsWriter = this.resultsWriterFactory.create(responseBody);
        /*
         * no Closing.runThenClose, unlike desktop_demo_app's input file processors: write closes the writer on every
         * path itself
         */
        resultsWriter.write(resultList, outputLocale);
        final String responseText = responseBody.toString();
        return ResponseEntity
                .ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(responseText)
                ;
    }

    /**
     * Gives the change calculator of a request: {@code FEWEST} when the request names none, otherwise the one it names.
     * <p>
     * Why not {@code @RequestParam(defaultValue = "FEWEST")}: Spring uses a default value for an empty parameter too,
     * so {@code ?calculator=} would silently get FEWEST, while {@code ?outputLocale=} is rejected; a blank value is
     * more likely a client mistake, e.g. an empty form field, than a request, so both parameters reject it the same
     * way, with a message that says to leave the parameter out.
     *
     * @param calculatorName The calculator's name from the request, e.g. {@code MOST}; {@code null} when absent.
     *
     * @return The change calculator.
     *
     * @throws CalculatorBlankException When {@code calculatorName} is empty or blank, e.g. {@code ?calculator=}.
     * @throws ChangeCalculatorRegistry.GetUnknownNameException When no calculator has that name, e.g. {@code BOGUS}.
     */
    private ChangeCalculatorBase calculatorOf(final String calculatorName) {
        if (calculatorName == null) {
            return this.changeCalculatorRegistry.get(ChangeCalculatorFewest.NAME);
        }
        if (calculatorName.isBlank()) {
            throw new CalculatorBlankException();
        }
        return this.changeCalculatorRegistry.get(calculatorName);
    }

    /**
     * Gives the output locale of a request: the configured default when the request names none, otherwise the one it
     * names.
     * <p>
     * Why not {@link CashRegisterProperties#setOutputLocaleLanguageTag(String)}: that changes the setting for the
     * whole application, so one request would change the output of every later one, and two requests at once would
     * see each other's locale. The locale is built here for this request only, with the same rules
     * ({@link Locale.Builder#setLanguageTag(String)}, which rejects an ill-formed tag rather than guessing, as
     * {@link Locale#forLanguageTag(String)} would).
     *
     * @param languageTag The language tag from the request, e.g. {@code fr-FR}; {@code null} when absent.
     *
     * @return The output locale.
     *
     * @throws OutputLocaleBlankException When {@code languageTag} is empty or blank, e.g. {@code ?outputLocale=}.
     * @throws OutputLocaleIllformedException When {@code languageTag} is not a well-formed language tag, e.g.
     * {@code en_US}.
     */
    private Locale outputLocaleOf(final String languageTag) {
        if (languageTag == null) {
            return this.cashRegisterProperties.getOutputLocale();
        }
        if (languageTag.isBlank()) {
            throw new OutputLocaleBlankException();
        }
        try {
            return new Locale.Builder()
                    .setLanguageTag(languageTag)
                    .build()
                    ;
        }
        catch (final IllformedLocaleException exception) {
            throw new OutputLocaleIllformedException(languageTag, exception);
        }
    }

    /**
     * Thrown by {@link #calculatorOf(String)} when the {@code calculator} query parameter is given but blank. Invalid
     * input: the client can leave the parameter out to get the default.
     */
    static final class CalculatorBlankException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception; its message names the parameter.
         */
        CalculatorBlankException() {
            super("the " + CALCULATOR_PARAMETER + " parameter must not be blank; leave it out to use the default, "
                    + ChangeCalculatorFewest.NAME);
        }
    }

    /**
     * Thrown by {@link #outputLocaleOf(String)} when the {@code outputLocale} query parameter is given but blank.
     * Invalid input: the client can leave the parameter out to get the default.
     */
    static final class OutputLocaleBlankException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception; its message names the parameter.
         */
        OutputLocaleBlankException() {
            super("the " + OUTPUT_LOCALE_PARAMETER + " parameter must not be blank; leave it out to use the default");
        }
    }

    /**
     * Thrown by {@link #outputLocaleOf(String)} when the {@code outputLocale} query parameter is not a well-formed IETF
     * BCP 47 language tag, e.g. {@code en_US}. Invalid input.
     */
    static final class OutputLocaleIllformedException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception; its message names the parameter and the tag.
         *
         * @param languageTag The tag given, e.g. {@code en_US}.
         * @param cause The failure from {@link java.util.Locale.Builder#setLanguageTag(String)}.
         */
        OutputLocaleIllformedException(final String languageTag, final IllformedLocaleException cause) {
            super("the " + OUTPUT_LOCALE_PARAMETER + " parameter is not a well-formed IETF BCP 47 language tag, e.g. "
                    + "en-US: " + languageTag, cause);
        }
    }
}
