package com.example.cashregister.app.rest;

/**
 * The example bodies that {@link ChangeApi}'s OpenAPI annotations show, for the OpenAPI description at
 * {@code /v3/api-docs} and the Swagger UI page at {@code /swagger-ui.html}.
 * <p>
 * Why a class of their own: they are long text blocks that only document the endpoint; kept in {@link ChangeApi},
 * they would come between its annotations. {@code ChangeControllerTests} and {@code ChangeControllerFailureTests}
 * compare them with real answers, and {@code ApiDocsTests} checks that the OpenAPI description publishes them, so an
 * example that drifts from the real answer fails a test.
 * <p>
 * Why examples rather than a schema for the error answers: springdoc's schema for
 * {@link org.springframework.http.ProblemDetail} shows a nested {@code properties} object, which the JSON on the wire
 * does not have (Spring writes any extra properties at the top level), so a schema would mislead; a real answer does
 * not.
 * <p>
 * The 403 example is {@link LoopbackHostFilter#FORBIDDEN_BODY} itself, since the filter writes that body.
 */
final class ChangeApiExamples {
    /**
     * The example request body shown on the Swagger UI page, where "Try it out" fills it in. The second row tenders
     * less than is owed, to show that one bad row is answered in its result rather than failing the request.
     */
    static final String REQUEST_BODY = """
            {
              "currency": "EUR",
              "inputLocale": "fr-FR",
              "owedAndTenderedList": [
                {
                  "owed": "3,00",
                  "tendered": "5,50"
                },
                {
                  "owed": "3,50",
                  "tendered": "1,00"
                }
              ]
            }
            """;
    /**
     * The example 200 answer: the answer to {@link #REQUEST_BODY} with the default calculator, FEWEST, and the
     * configured output locale, en-US. The first row has its change, as coins with their counts; the second row, which
     * tenders less than is owed, has no change and one error, marked as invalid input (the client's to fix).
     * <p>
     * The ids are examples: each answer gets new ones, so {@code ChangeControllerTests} compares a real answer with
     * this one apart from them.
     */
    static final String RESPONSE_BODY = """
            {
              "outputLocale" : "en-US",
              "results" : [ {
                "id" : "06a0cbf5-6910-4517-a319-a71ef6d7196e",
                "calculator" : "FEWEST",
                "owed" : "€3.00 (EUR)",
                "tendered" : "€5.50 (EUR)",
                "change" : "€2.50 (EUR)",
                "pieces" : [ {
                  "name" : "two euro coin",
                  "value" : "€2.00 (EUR)",
                  "count" : 1
                }, {
                  "name" : "50 euro cent coin",
                  "value" : "€0.50 (EUR)",
                  "count" : 1
                } ],
                "errors" : [ ]
              }, {
                "id" : "2c94e26a-cd20-4c37-8bfe-abfd9f444ab2",
                "calculator" : "FEWEST",
                "owed" : "€3.50 (EUR)",
                "tendered" : "€1.00 (EUR)",
                "change" : null,
                "pieces" : [ ],
                "errors" : [ {
                  "type" : "TenderedValueLessThanOwedValueException",
                  "message" : "the tendered value must not be less than the owed value",
                  "invalidInput" : true
                } ]
              } ]
            }
            """;
    /**
     * An example 400 answer, an RFC 9457 problem details object.
     */
    static final String BAD_REQUEST_BODY = """
            {
              "detail": "unknown change calculator: BOGUS; available: [FEWEST, MOST, RANDOM, TANGO]",
              "status": 400,
              "title": "Bad Request"
            }
            """;
    /**
     * An example 415 answer, written by Spring MVC itself.
     */
    static final String UNSUPPORTED_MEDIA_TYPE_BODY = """
            {
              "detail": "Content-Type 'text/plain' is not supported.",
              "status": 415,
              "title": "Unsupported Media Type"
            }
            """;
    /**
     * An example 500 answer; its detail is always {@link ChangeExceptionHandler#FAILURE_DETAIL}.
     * <p>
     * Why concatenation and not a text block with {@code formatted}: an annotation value must be a compile-time
     * constant, and a method call is not one. The detail is put in as is, not escaped, so
     * {@link ChangeExceptionHandler#FAILURE_DETAIL} must not contain a quote, a backslash or a control character;
     * {@code ChangeControllerFailureTests} parses this example, so such a character would fail it.
     */
    static final String INTERNAL_SERVER_ERROR_BODY = "{\n"
            + "  \"detail\": \"" + ChangeExceptionHandler.FAILURE_DETAIL + "\",\n"
            + "  \"status\": 500,\n"
            + "  \"title\": \"Internal Server Error\"\n"
            + "}\n";

    /**
     * Not instantiated; the class only holds constants.
     */
    private ChangeApiExamples() {
    }
}
