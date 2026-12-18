package com.example.cashregister.app.rest;

import com.example.cashregister.core.calc.ChangeCalculatorRegistry;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.hamcrest.collection.IsIterableContainingInAnyOrder.containsInAnyOrder;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.StringContains.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests the API documentation from springdoc-openapi: the OpenAPI description at {@code /v3/api-docs} and the Swagger
 * UI page at {@code /swagger-ui.html}.
 */
@SpringBootTest(classes = RestApplication.class)
@AutoConfigureMockMvc
public class ApiDocsTests {
    /**
     * The JSON path of the change operation in the OpenAPI description.
     */
    private static final String CHANGE_OPERATION_PATH = "$.paths['/api/change'].post";

    /**
     * Runs requests through the application's filters and controllers, without a server.
     */
    @Autowired
    private MockMvc mockMvc;

    /**
     * The calculator names the description must list.
     */
    @Autowired
    private ChangeCalculatorRegistry changeCalculatorRegistry;

    /**
     * The description documents the change operation with its title, its parameters, each of its answers and the
     * example request body.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void apiDocs_describesChangeOperation_test() throws Exception {
        this.mockMvc
                .perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title", equalTo("Cash register change API")))
                .andExpect(jsonPath(CHANGE_OPERATION_PATH + ".summary", equalTo("Calculate change")))
                .andExpect(jsonPath(
                        CHANGE_OPERATION_PATH + ".parameters[*].name",
                        containsInAnyOrder(
                                ChangeController.CALCULATOR_PARAMETER,
                                ChangeController.OUTPUT_LOCALE_PARAMETER)))
                .andExpect(jsonPath(
                        CHANGE_OPERATION_PATH + ".responses.keys()",
                        containsInAnyOrder("200", "400", "403", "415", "500")))
                .andExpect(content().string(containsString("owedAndTenderedList")))
                ;
    }

    /**
     * The calculator names the description lists, filled in by {@link ChangeApiDocsConfig}, are exactly those of
     * {@link ChangeCalculatorRegistry}: the customizer is registered and runs, end to end. Its own logic is tested by
     * {@code ChangeApiDocsConfigTests}.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void apiDocs_calculatorNames_matchRegistry_test() throws Exception {
        final List<String> calculatorNames = this.changeCalculatorRegistry.getNames();
        final String[] calculatorNameArray = calculatorNames.toArray(new String[0]);

        final String calculatorEnumPath = CHANGE_OPERATION_PATH
                + ".parameters[?(@.name == '" + ChangeController.CALCULATOR_PARAMETER + "')].schema.enum[*]";

        this.mockMvc
                .perform(get("/v3/api-docs"))
                .andExpect(jsonPath(calculatorEnumPath, containsInAnyOrder(calculatorNameArray)))
                ;
    }

    /**
     * The 200 answer is described as a JSON object, not left without a schema, with
     * {@link ChangeApiExamples#RESPONSE_BODY} as its example; and the published 400, 403, 415 and 500 examples are
     * exactly the ones the tests compare real answers with, e.g. {@link ChangeApiExamples#BAD_REQUEST_BODY}. springdoc
     * publishes an example as the JSON it holds, not as text, so both sides are parsed before they are compared. The
     * 200 example is checked by a few of its values only, since springdoc may publish it without its {@code null}
     * values; {@code ChangeControllerTests} compares the whole example with a real answer.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void apiDocs_answerSchemaAndExamples_test() throws Exception {
        final String apiDocs = this.mockMvc
                .perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(
                        CHANGE_OPERATION_PATH + ".responses['200'].content['application/json'].schema.type",
                        equalTo("object")))
                .andExpect(jsonPath(
                        CHANGE_OPERATION_PATH + ".responses['200'].content['application/json'].example.outputLocale",
                        equalTo("en-US")))
                .andExpect(jsonPath(
                        CHANGE_OPERATION_PATH
                                + ".responses['200'].content['application/json'].example.results[1].errors[0].type",
                        equalTo("TenderedValueLessThanOwedValueException")))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8)
                ;
        final DocumentContext apiDocsContext = JsonPath.parse(apiDocs);
        assertPublishedExample(apiDocsContext, "400", ChangeApiExamples.BAD_REQUEST_BODY);
        assertPublishedExample(apiDocsContext, "403", LoopbackHostFilter.FORBIDDEN_BODY);
        assertPublishedExample(apiDocsContext, "415", ChangeApiExamples.UNSUPPORTED_MEDIA_TYPE_BODY);
        assertPublishedExample(apiDocsContext, "500", ChangeApiExamples.INTERNAL_SERVER_ERROR_BODY);
    }

    /**
     * Checks that the example published for an answer is the given example body, as parsed JSON.
     *
     * @param apiDocsContext The parsed OpenAPI description.
     * @param responseCode The answer's status code, e.g. {@code "400"}.
     * @param exampleBody The example body the controller declares, e.g.
     * {@link ChangeApiExamples#BAD_REQUEST_BODY}.
     */
    private static void assertPublishedExample(
            final DocumentContext apiDocsContext,
            final String responseCode,
            final String exampleBody) {
        final String examplePath = CHANGE_OPERATION_PATH + ".responses['" + responseCode + "'].content['"
                + MediaType.APPLICATION_PROBLEM_JSON_VALUE + "'].example";
        final Map<String, Object> published = apiDocsContext.read(examplePath);
        final Map<String, Object> expected = JsonPath
                .parse(exampleBody)
                .read("$");
        MatcherAssert.assertThat(published, equalTo(expected));
    }

    /**
     * {@code /swagger-ui.html} redirects to the Swagger UI page, which is served as HTML.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void swaggerUi_served_test() throws Exception {
        this.mockMvc
                .perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/swagger-ui/index.html"))
                ;
        this.mockMvc
                .perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                ;
    }
}
