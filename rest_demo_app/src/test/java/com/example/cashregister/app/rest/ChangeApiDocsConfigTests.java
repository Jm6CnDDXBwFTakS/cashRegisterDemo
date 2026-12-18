package com.example.cashregister.app.rest;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsNull.nullValue;

/**
 * Tests of {@link ChangeApiDocsConfig#listCalculatorNames(OpenAPI, List)} on a description built by hand, so the names
 * are ones the test chose rather than the registry's; {@code ApiDocsTests} checks the real description.
 */
public class ChangeApiDocsConfigTests {
    /**
     * The calculator parameter gets exactly the given names as its allowed values and keeps its default; the output
     * locale parameter is left alone.
     */
    @Test
    public void listCalculatorNames_onlyCalculatorParameter_test() {
        final StringSchema calculatorSchema = new StringSchema();
        calculatorSchema.setDefault("FEWEST");
        final Parameter calculatorParameter = new Parameter()
                .name(ChangeController.CALCULATOR_PARAMETER)
                .schema(calculatorSchema)
                ;
        final StringSchema outputLocaleSchema = new StringSchema();
        final Parameter outputLocaleParameter = new Parameter()
                .name(ChangeController.OUTPUT_LOCALE_PARAMETER)
                .schema(outputLocaleSchema)
                ;
        final Operation changeOperation = new Operation()
                .addParametersItem(calculatorParameter)
                .addParametersItem(outputLocaleParameter)
                ;
        final PathItem changePathItem = new PathItem().post(changeOperation);
        final Paths paths = new Paths().addPathItem(
                ChangeController.BASE_PATH + ChangeController.CHANGE_PATH,
                changePathItem);
        final OpenAPI openApi = new OpenAPI().paths(paths);
        final List<String> calculatorNames = List.of("ALPHA", "BETA");

        ChangeApiDocsConfig.listCalculatorNames(openApi, calculatorNames);

        MatcherAssert.assertThat(calculatorSchema.getEnum(), equalTo(calculatorNames));
        MatcherAssert.assertThat(calculatorSchema.getDefault(), equalTo("FEWEST"));
        MatcherAssert.assertThat(outputLocaleSchema.getEnum(), nullValue());
    }
}
