package com.example.cashregister.app.rest;

import com.example.cashregister.core.calc.ChangeCalculatorFewest;
import com.example.cashregister.core.calc.ChangeCalculatorMost;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.collection.IsEmptyCollection.empty;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsNot.not;
import static org.hamcrest.core.StringContains.containsString;
import static org.hamcrest.core.StringStartsWith.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests {@link ChangeController} and {@link ChangeExceptionHandler} through Spring MVC, with {@link MockMvc}: the
 * requests go through the whole MVC stack (parameter binding, the controller, the exception handlers and the JSON
 * answer), without a real web server. {@code RestApplicationServerTests} sends requests through a real server.
 * <p>
 * The requests use the JSON input format; the answers are checked with JSON paths, e.g. {@code $.results[0]}.
 */
@SpringBootTest(classes = RestApplication.class)
@AutoConfigureMockMvc
public class ChangeControllerTests {
    /**
     * The change endpoint's full path.
     */
    private static final String CHANGE_URL = ChangeController.BASE_PATH + ChangeController.CHANGE_PATH;
    /**
     * A copy of the desktop application's sample input: three EUR rows written in fr-FR, the second of which tenders
     * less than is owed.
     */
    private static final String SAMPLE_EUR_RESOURCE_NAME = "/samples/sample_EUR_1.json";

    /**
     * Runs requests through the application's filters and controllers, without a server.
     */
    @Autowired
    private MockMvc mockMvc;

    /**
     * Without parameters, the default calculator ({@code FEWEST}) and the configured output locale ({@code en-US}) are
     * used. All three rows are answered, the second with its errors, so one bad row does not fail the request.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_sampleInput_resultsWithDefaults_test() throws Exception {
        final String requestBody = readResource(SAMPLE_EUR_RESOURCE_NAME);

        this.postChange("", requestBody)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.outputLocale", equalTo("en-US")))
                .andExpect(jsonPath("$.results", hasSize(3)))
                .andExpect(jsonPath("$.results[0].calculator", equalTo(ChangeCalculatorFewest.NAME)))
                .andExpect(jsonPath("$.results[0].errors", empty()))
                .andExpect(jsonPath("$.results[1].errors", hasSize(1)))
                .andExpect(jsonPath("$.results[1].errors[0].invalidInput", equalTo(true)))
                .andExpect(jsonPath("$.results[2].errors", empty()))
                ;
    }

    /**
     * The {@code calculator} and {@code outputLocale} parameters are used: {@code MOST} gives 2.50 EUR as 250 one cent
     * coins, and the answer names {@code fr-FR}, in which the amounts are written with a decimal comma.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_calculatorAndOutputLocale_used_test() throws Exception {
        final String requestBody = readResource(SAMPLE_EUR_RESOURCE_NAME);

        this.postChange("?calculator=MOST&outputLocale=fr-FR", requestBody)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outputLocale", equalTo("fr-FR")))
                .andExpect(jsonPath("$.results[0].calculator", equalTo(ChangeCalculatorMost.NAME)))
                .andExpect(jsonPath("$.results[0].change", startsWith("2,50")))
                .andExpect(jsonPath("$.results[0].pieces", hasSize(1)))
                .andExpect(jsonPath("$.results[0].pieces[0].count", equalTo(250)))
                ;
    }

    /**
     * An unknown calculator is invalid input: 400, with problem details that name it and the available ones.
     * The answer matches the example in the OpenAPI description, {@link ChangeApiExamples#BAD_REQUEST_BODY},
     * field for field ({@link JsonCompareMode#STRICT}: no missing and no extra fields), so the example cannot drift
     * from the real answer.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_unknownCalculator_badRequest_test() throws Exception {
        final String requestBody = readResource(SAMPLE_EUR_RESOURCE_NAME);

        this.postChange("?calculator=BOGUS", requestBody)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status", equalTo(400)))
                .andExpect(jsonPath("$.title", equalTo("Bad Request")))
                .andExpect(jsonPath("$.detail", containsString("BOGUS")))
                .andExpect(jsonPath("$.detail", containsString("FEWEST")))
                .andExpect(content().json(ChangeApiExamples.BAD_REQUEST_BODY, JsonCompareMode.STRICT))
                ;
    }

    /**
     * An output locale that is not a well-formed language tag, e.g. {@code en_US} with an underscore, is invalid
     * input: 400, with the tag and the reason in the detail.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_illformedOutputLocale_badRequest_test() throws Exception {
        final String requestBody = readResource(SAMPLE_EUR_RESOURCE_NAME);

        this.postChange("?outputLocale=en_US", requestBody)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("not a well-formed IETF BCP 47 language tag")))
                .andExpect(jsonPath("$.detail", containsString("en_US")))
                ;
    }

    /**
     * A blank output locale, e.g. {@code ?outputLocale=}, is invalid input: 400. A blank value is more likely a client
     * mistake, e.g. an empty form field, than a request. Without the check, {@link java.util.Locale.Builder} would
     * still reject both an empty value and one of only spaces, but as ill-formed ("Empty subtag", "Invalid subtag"),
     * which does not tell the client what to do; the check gives both one clear message: leave the parameter out to
     * use the default. (A well-formed tag such as {@code und} is a request, and is accepted.)
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_blankOutputLocale_badRequest_test() throws Exception {
        final String requestBody = readResource(SAMPLE_EUR_RESOURCE_NAME);

        this.postChange("?outputLocale=", requestBody)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("must not be blank")))
                ;
    }

    /**
     * A blank calculator, e.g. {@code ?calculator=} or {@code ?calculator=%20}, is invalid input: 400, as a blank
     * output locale is, for the same reason. With {@code @RequestParam(defaultValue = "FEWEST")}, Spring would use the
     * default value for the empty one, so it would silently get FEWEST, while the one of a space would get "unknown
     * change calculator". (The space is written as is here: MockMvc takes the URL as a template and encodes it, so
     * {@code %20} would arrive as the text {@code %20}.)
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_blankCalculator_badRequest_test() throws Exception {
        final String requestBody = readResource(SAMPLE_EUR_RESOURCE_NAME);

        for (final String query : List.of("?calculator=", "?calculator= ")) {
            this.postChange(query, requestBody)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail", containsString("the calculator parameter must not be blank")))
                    ;
        }
    }

    /**
     * JSON that does not parse is invalid input: 400, with Jackson's reason after the parser's message.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_unparsableJson_badRequest_test() throws Exception {
        this.postChange("", "{\"currency\":")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", startsWith("could not map value to input model: ")))
                ;
    }

    /**
     * A misspelled property, e.g. {@code "curency"}, is invalid input: 400, naming the property. This checks that the
     * parser uses the project's JSON mapper, which rejects unknown properties, and not the {@code @Primary} one that
     * Spring Boot creates in a web application, which ignores them: with that one, the request would be answered 200,
     * in the configured currency instead of EUR.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_unknownProperty_badRequest_test() throws Exception {
        final String requestBody = "{\"curency\":\"EUR\","
                + "\"owedAndTenderedList\":[{\"owed\":\"1.00\",\"tendered\":\"2.00\"}]}";

        this.postChange("", requestBody)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", startsWith("could not map value to input model: ")))
                .andExpect(jsonPath("$.detail", containsString("\"curency\"")))
                ;
    }

    /**
     * A request without rows is invalid input: 400.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_noRows_badRequest_test() throws Exception {
        final String requestBody = "{\"currency\":\"USD\",\"inputLocale\":\"en-US\",\"owedAndTenderedList\":[]}";

        this.postChange("", requestBody)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", equalTo("input args list must not be empty")))
                ;
    }

    /**
     * More rows than {@code cashregister.max-input-rows} (10,000 by default) is invalid input: 400, with the wrapper's
     * message and its cause's, which says why.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_tooManyRows_badRequest_test() throws Exception {
        final String requestBody = usdRequestBody(10_001);

        this.postChange("", requestBody)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", startsWith("the input model is not valid: the input has 10001")))
                ;
    }

    /**
     * A body over {@code cashregister.max-input-bytes} (1 MiB by default) is invalid input: 400. The limit's message
     * appears once, although Jackson's exception repeats it before its cause gives it again (see
     * {@link ChangeExceptionHandler#messagesOf(Throwable)}).
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_tooLarge_badRequest_test() throws Exception {
        /* 34 bytes a row with its comma, so 40,000 rows is about 1.36 MB, over 1 MiB. It is over the row limit too,
            but the rows are counted only after the whole body is read, so the byte limit fails first. */
        final String requestBody = usdRequestBody(40_000);

        final String responseBody = this.postChange("", requestBody)
                .andExpect(status().isBadRequest())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8)
                ;
        final String limitMessage = "the input is larger than the limit of 1048576 bytes";
        final int firstIndex = responseBody.indexOf(limitMessage);
        final int lastIndex = responseBody.lastIndexOf(limitMessage);
        MatcherAssert.assertThat(firstIndex, not(equalTo(-1)));
        MatcherAssert.assertThat(lastIndex, equalTo(firstIndex));
    }

    /**
     * A body not sent as {@code application/json}, e.g. as {@code text/plain}, is answered by Spring MVC itself, before
     * the controller runs: 415, also as problem details ({@code spring.mvc.problemdetails.enabled}). The 415 answer
     * matches the example in the OpenAPI description, {@link ChangeApiExamples#UNSUPPORTED_MEDIA_TYPE_BODY}, field for
     * field ({@link JsonCompareMode#STRICT}: no missing and no extra fields), so the example cannot drift from the real
     * answer. A body that is not JSON but is sent as {@code application/json} reaches the controller and gets 400
     * instead.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_notJson_unsupportedMediaType_test() throws Exception {
        this.mockMvc
                .perform(post(CHANGE_URL)
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("1.00,2.00"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(content().json(ChangeApiExamples.UNSUPPORTED_MEDIA_TYPE_BODY, JsonCompareMode.STRICT))
                ;
    }

    /**
     * An {@code Accept} header that rules out JSON is answered by Spring MVC itself with 406, and a GET with 405,
     * before the controller runs; the README and the controller's Javadoc list both.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_notAcceptableAndMethodNotAllowed_test() throws Exception {
        final String requestBody = usdRequestBody(1);
        this.mockMvc
                .perform(post(CHANGE_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_XML)
                        .content(requestBody))
                .andExpect(status().isNotAcceptable())
                ;
        this.mockMvc
                .perform(get(CHANGE_URL))
                .andExpect(status().isMethodNotAllowed())
                ;
    }

    /**
     * The example request body of the OpenAPI description, which "Try it out" sends, is answered with the example
     * answer, {@link ChangeApiExamples#RESPONSE_BODY}: 200, the first row with its change, and the second row, which
     * tenders less than is owed, with its error. Compared as parsed JSON, value for value, apart from the ids, which
     * are new in every answer; so the example cannot drift from the real answer.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_exampleRequestBody_exampleAnswer_test() throws Exception {
        final String answer = this.postChange("", ChangeApiExamples.REQUEST_BODY)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8)
                ;

        final Object actual = withBlankIds(answer);
        final Object expected = withBlankIds(ChangeApiExamples.RESPONSE_BODY);
        MatcherAssert.assertThat(actual, equalTo(expected));
    }

    /**
     * A well-formed output locale that Java has no locale data for, e.g. {@code und} or {@code zz}, is accepted and
     * writes the amounts the way the root locale does: {@code US$}, a no-break space (U+00A0), and {@code 1.00}, as
     * the README says.
     *
     * @param languageTag The output locale's language tag.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @ParameterizedTest
    @ValueSource(strings = {"und", "zz"})
    public void calculateChange_outputLocaleWithoutData_rootFormat_test(final String languageTag) throws Exception {
        final String requestBody = usdRequestBody(1);
        this.postChange("?outputLocale=" + languageTag, requestBody)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outputLocale", equalTo(languageTag)))
                .andExpect(jsonPath("$.results[0].change", startsWith("US$\u00a01.00")))
                ;
    }

    /**
     * Posts a JSON body to the change endpoint.
     *
     * @param query The query string, e.g. {@code ?calculator=MOST}, or empty.
     * @param requestBody The JSON body.
     *
     * @return The result, to check.
     *
     * @throws Exception When MockMvc fails.
     */
    private ResultActions postChange(final String query, final String requestBody) throws Exception {
        final MockHttpServletRequestBuilder request = post(CHANGE_URL + query)
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody)
                ;
        return this.mockMvc.perform(request);
    }

    /**
     * Parses a JSON answer of the change endpoint, with each result's {@code id} blanked, so two answers that differ
     * only in their ids compare as equal. Example: {@code "id" : "06a0cbf5-..."} becomes {@code "id" : ""}.
     *
     * @param json The answer.
     *
     * @return The parsed answer: maps, lists and values, which compare with {@code equals}.
     */
    private static Object withBlankIds(final String json) {
        final DocumentContext context = JsonPath.parse(json);
        context.set("$.results[*].id", "");
        return context.read("$");
    }

    /**
     * Builds a USD request body with the given number of rows, each owing 1.00 and tendering 2.00.
     *
     * @param rowCount The number of rows.
     *
     * @return The JSON body.
     */
    private static String usdRequestBody(final int rowCount) {
        final String row = "{\"owed\":\"1.00\",\"tendered\":\"2.00\"}";
        final List<String> rowList = Collections.nCopies(rowCount, row);
        final String rows = String.join(",", rowList);
        return "{\"currency\":\"USD\",\"inputLocale\":\"en-US\",\"owedAndTenderedList\":[" + rows + "]}";
    }

    /**
     * Reads a classpath resource as UTF-8 text.
     *
     * @param resourceName The resource name, e.g. {@link #SAMPLE_EUR_RESOURCE_NAME}.
     *
     * @return The text.
     *
     * @throws IOException When the resource cannot be read.
     */
    private static String readResource(final String resourceName) throws IOException {
        try (final InputStream inputStream = ChangeControllerTests.class.getResourceAsStream(resourceName)) {
            final byte[] bytes = inputStream.readAllBytes();
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }
}
