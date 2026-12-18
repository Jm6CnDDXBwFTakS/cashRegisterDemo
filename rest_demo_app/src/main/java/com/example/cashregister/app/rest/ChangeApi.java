package com.example.cashregister.app.rest;

import com.example.cashregister.core.calc.ChangeCalculatorFewest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.io.InputStream;

/**
 * The OpenAPI documentation of the change endpoint, {@code POST /api/change}, which {@link ChangeController}
 * implements; for the OpenAPI description at {@code /v3/api-docs} and the Swagger UI page at
 * {@code /swagger-ui.html}.
 * <p>
 * Why an interface of its own: the {@code io.swagger.v3.oas.annotations} annotations only document the endpoint, they
 * do not change how a request is handled, and they are long; on the controller they would bury its behavior.
 * springdoc reads them from the interface a controller implements. They are needed at all because the body is taken
 * as a raw {@link InputStream}, from which springdoc cannot tell the JSON format. Their example bodies are in
 * {@link ChangeApiExamples}.
 * <p>
 * What stays on the controller: the Spring MVC annotations, {@code @RequestMapping}, {@code @PostMapping} and
 * {@code @RequestParam}, since they decide how a request is handled, and that is read in one place, next to the code
 * that handles it.
 * <p>
 * The calculator parameter's allowed values are not written here: {@link ChangeApiDocsConfig} fills them in from
 * {@link com.example.cashregister.core.calc.ChangeCalculatorRegistry}, so a new calculator is documented without an
 * edit here.
 */
@Tag(name = "Change", description = "Calculates change for owed and tendered amounts.")
interface ChangeApi {
    /**
     * Calculates the change for every owed and tendered pair in the request body, and answers with the results; see
     * {@link ChangeController#calculateChange(String, String, InputStream)}.
     *
     * @param calculatorName The change calculator's name, e.g. {@code MOST}; when absent, {@code FEWEST}.
     * @param outputLocaleLanguageTag The output locale as an IETF BCP 47 language tag, e.g. {@code fr-FR}; when absent,
     * the configured default output locale.
     * @param requestBody The request body, in the JSON input format.
     *
     * @return 200 with the results, in the JSON output format.
     */
    @Operation(
            summary = "Calculate change",
            description = "Calculates the change for each owed and tendered pair. The request body uses the JSON "
                    + "input file format, and the response the JSON output file format. A row that cannot be "
                    + "calculated, e.g. less tendered than owed, does not fail the request: its result lists its "
                    + "errors.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    description = "The currency (ISO 4217 code), the input locale (IETF BCP 47 language tag) the "
                            + "amounts are written in, and the owed and tendered pairs.",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            examples = @ExampleObject(
                                    name = "EUR, written in fr-FR",
                                    value = ChangeApiExamples.REQUEST_BODY))))
    @ApiResponse(
            responseCode = "200",
            description = "The results, one per row, in the JSON output file format.",
            content = @Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(type = "object"),
                    examples = @ExampleObject(value = ChangeApiExamples.RESPONSE_BODY)))
    @ApiResponse(
            responseCode = "400",
            description = "The request as a whole is invalid input, e.g. an unknown or blank calculator, an "
                    + "ill-formed or blank output locale, JSON that does not parse, or too many rows.",
            content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = @ExampleObject(value = ChangeApiExamples.BAD_REQUEST_BODY)))
    @ApiResponse(
            responseCode = "403",
            description = "The request's Host header names anything but 127.0.0.1, [::1] or localhost, e.g. a request "
                    + "from a web page through DNS rebinding; answered before the request is read.",
            content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = @ExampleObject(value = LoopbackHostFilter.FORBIDDEN_BODY)))
    @ApiResponse(
            responseCode = "415",
            description = "The body is not sent as application/json; answered by Spring MVC itself.",
            content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = @ExampleObject(value = ChangeApiExamples.UNSUPPORTED_MEDIA_TYPE_BODY)))
    @ApiResponse(
            responseCode = "500",
            description = "The application failed; the server log has the details. This body is for the project's own "
                    + "exceptions; any other failure, e.g. a bug, gets Spring Boot's default error body, which is not "
                    + "problem details and shows no message.",
            content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = @ExampleObject(value = ChangeApiExamples.INTERNAL_SERVER_ERROR_BODY)))
    ResponseEntity<String> calculateChange(
            @Parameter(
                    description = "The change calculator: FEWEST gives the fewest pieces, MOST the most, RANDOM a "
                            + "random mix, and TANGO the fewest, or a random mix when the owed amount in minor units "
                            + "(e.g. cents, so 1.50 USD is 150) is divisible by the configured divisor.",
                    schema = @Schema(defaultValue = ChangeCalculatorFewest.NAME))
            String calculatorName,
            @Parameter(
                    description = "The output locale, as an IETF BCP 47 language tag; it decides how the owed, "
                            + "tendered, change and piece values in the response are written (error messages use "
                            + "the configured output locale). Default: the configured output locale. Any "
                            + "well-formed tag is accepted, as in the properties file; one Java has no data for, e.g. "
                            + "und or zz, "
                            + "writes the amounts the way the root locale does, e.g. US$ 1.00 (USD), with a "
                            + "no-break space (U+00A0) after US$.",
                    example = "fr-FR")
            String outputLocaleLanguageTag,
            InputStream requestBody);
}
