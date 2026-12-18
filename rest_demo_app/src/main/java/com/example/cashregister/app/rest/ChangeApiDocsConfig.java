package com.example.cashregister.app.rest;

import com.example.cashregister.core.calc.ChangeCalculatorRegistry;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Completes the OpenAPI description of {@link ChangeApi} with what annotations cannot hold: the calculator parameter's
 * allowed values, taken from {@link ChangeCalculatorRegistry#getNames()} when the description is built.
 * <p>
 * Why not {@code @Schema(allowableValues = ...)} on the parameter: an annotation value must be a compile-time
 * constant, so the names would be written out a second time, and a calculator added to the registry would be missing
 * from the description until someone noticed. Here the description lists exactly the calculators the endpoint
 * accepts, e.g. {@code [FEWEST, MOST, RANDOM, TANGO]} in this application, which includes tango_lib.
 */
@Configuration
class ChangeApiDocsConfig {
    /**
     * Spring qualifier of {@link #calculatorNamesCustomizer(ChangeCalculatorRegistry)}.
     */
    static final String CALCULATOR_NAMES_CUSTOMIZER_QUALIFIER =
            "com.example.cashregister.app.rest.ChangeApiDocsConfig.calculatorNamesCustomizer";
    /**
     * The path of the change endpoint in the description, e.g. {@code /api/change}.
     */
    private static final String CHANGE_ENDPOINT_PATH = ChangeController.BASE_PATH + ChangeController.CHANGE_PATH;

    /**
     * Creates the one instance; only Spring calls it.
     */
    ChangeApiDocsConfig() {
    }

    /**
     * The bean that lists the calculator names in the description; springdoc calls every {@link OpenApiCustomizer}
     * bean once it has read the annotations.
     *
     * @param changeCalculatorRegistry The calculators the endpoint accepts.
     *
     * @return The customizer; see {@link #listCalculatorNames(OpenAPI, List)}.
     */
    @Bean(CALCULATOR_NAMES_CUSTOMIZER_QUALIFIER)
    OpenApiCustomizer calculatorNamesCustomizer(final ChangeCalculatorRegistry changeCalculatorRegistry) {
        return (final OpenAPI openApi) -> {
            final List<String> calculatorNames = changeCalculatorRegistry.getNames();
            listCalculatorNames(openApi, calculatorNames);
        };
    }

    /**
     * Sets the allowed values of the change operation's {@link ChangeController#CALCULATOR_PARAMETER} parameter to
     * {@code calculatorNames}, keeping the rest of its schema, e.g. its default, as the annotations made it.
     * <p>
     * Why a raw {@link Schema}: {@link Parameter#getSchema()} returns one, and its element type, which
     * {@link Schema#setEnum(List)} takes, depends on the OpenAPI version springdoc writes; the names are strings in
     * every version.
     *
     * @param openApi The description springdoc built from the annotations.
     * @param calculatorNames The names to list, e.g. {@code [FEWEST, MOST]}.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static void listCalculatorNames(final OpenAPI openApi, final List<String> calculatorNames) {
        final PathItem changePathItem = openApi
                .getPaths()
                .get(CHANGE_ENDPOINT_PATH);
        final Operation changeOperation = changePathItem.getPost();
        changeOperation
                .getParameters()
                .stream()
                .filter((final Parameter parameter) -> {
                    return ChangeController.CALCULATOR_PARAMETER.equals(parameter.getName());
                })
                .forEach((final Parameter parameter) -> {
                    final Schema schema = parameter.getSchema();
                    schema.setEnum(calculatorNames);
                })
                ;
    }
}
