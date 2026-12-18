package com.example.cashregister.core.output;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.calc.ChangeCalculatorFewest;
import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.shared.exceptions.ErrorOutput;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import com.example.cashregister.core.shared.mappers.ObjectMapperConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;

import java.util.List;
import java.util.Locale;

import static org.hamcrest.collection.IsEmptyCollection.empty;
import static org.hamcrest.collection.IsIterableContainingInOrder.contains;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsNull.nullValue;
import static org.hamcrest.core.StringContains.containsString;

/**
 * Tests of {@link OutputModelMapper} and the output models it makes, {@link ResultOutput} and {@link PieceOutput}:
 * amounts in the given output locale, placeholders as {@code null}, and each reason of a failed row listed once.
 */
@SpringBootTest(classes = TestConfig.class)
public class OutputModelMapperTests {
    @Autowired
    @Qualifier(ObjectMapperConfig.JSON_OBJECT_MAPPER_QUALIFIER)
    private ObjectMapper objectMapper;

    @Autowired
    private OutputModelMapper outputModelMapper;

    @Autowired
    private ChangeCalculatorFewest calculatorFewest;

    /**
     * Every amount, owed, tendered, the change and each piece's value, is written in the given locale (here French,
     * not the configured en-US), and the document names that locale; the pieces come largest first, each with its
     * count.
     */
    @Test
    public void mapToResultsDocument_amountsInGivenLocale_test() {
        final CalculateChangeResult result = this.eurResult(300, 550);

        final CalculateChangeResultsWriter.ResultsDocument document =
                this.outputModelMapper.mapToResultsDocument(List.of(result), Locale.FRANCE);

        MatcherAssert.assertThat(document.outputLocale(), equalTo("fr-FR"));
        final ResultOutput output = document.results().getFirst();
        MatcherAssert.assertThat(output.id(), equalTo(result.getUuid()));
        MatcherAssert.assertThat(output.calculator(), equalTo(ChangeCalculatorFewest.NAME));
        MatcherAssert.assertThat(output.owed(), equalTo(eur(300).toString(Locale.FRANCE)));
        MatcherAssert.assertThat(output.tendered(), equalTo(eur(550).toString(Locale.FRANCE)));
        MatcherAssert.assertThat(output.change(), equalTo(eur(250).toString(Locale.FRANCE)));
        MatcherAssert.assertThat(output.change(), containsString("2,50"));
        final PieceOutput twoEuros = new PieceOutput("two euro coin", eur(200).toString(Locale.FRANCE), 1);
        final PieceOutput fiftyCents = new PieceOutput("50 euro cent coin", eur(50).toString(Locale.FRANCE), 1);
        MatcherAssert.assertThat(output.pieces(), contains(twoEuros, fiftyCents));
        MatcherAssert.assertThat(output.errors(), empty());
    }

    /**
     * A piece given more than once is one entry with its count: 0.04 EUR is two 2 euro cent coins.
     */
    @Test
    public void mapToResultOutput_pieceCount_test() {
        final CalculateChangeResult result = this.eurResult(100, 104);

        final ResultOutput output = this.outputModelMapper.mapToResultOutput(result, Locale.US);

        final PieceOutput twoCents = new PieceOutput("2 euro cent coin", eur(2).toString(Locale.US), 2);
        MatcherAssert.assertThat(output.pieces(), contains(twoCents));
    }

    /**
     * Mapping one result, as the REPL does, gives the same output as mapping it in a document, as the results writers
     * do.
     */
    @Test
    public void mapToResultOutput_sameAsInDocument_test() {
        final CalculateChangeResult result = this.eurResult(300, 550);

        final ResultOutput single = this.outputModelMapper.mapToResultOutput(result, Locale.US);
        final CalculateChangeResultsWriter.ResultsDocument document =
                this.outputModelMapper.mapToResultsDocument(List.of(result), Locale.US);

        MatcherAssert.assertThat(single, equalTo(document.results().getFirst()));
    }

    /**
     * Args the validator rejects, here tendered less than owed, give the validator's reason only, once: not also the
     * calculator's wrappers, which only say the args are invalid. The amounts are still written, as they were parsed.
     */
    @Test
    public void mapToResultOutput_invalidArgs_argsReasonsOnly_test() {
        final CalculateChangeResult result = this.eurResult(350, 100);

        final ResultOutput output = this.outputModelMapper.mapToResultOutput(result, Locale.US);

        final ErrorOutput tooLittle = new ErrorOutput(
                "TenderedValueLessThanOwedValueException",
                "the tendered value must not be less than the owed value",
                true);
        MatcherAssert.assertThat(output.errors(), contains(tooLittle));
        MatcherAssert.assertThat(output.owed(), equalTo(eur(350).toString(Locale.US)));
        MatcherAssert.assertThat(output.change(), nullValue());
        MatcherAssert.assertThat(output.pieces(), empty());
    }

    /**
     * Args a parser could not read are written with {@code null} amounts, not with their {@link CurrencyValue#INVALID}
     * placeholder, which would show a made-up amount, e.g. {@code -¤9,223,372,036,854,775,808 (XXX)}; their errors are
     * the parser's reasons, without the marker that only says the args are intentionally invalid.
     */
    @Test
    public void mapToResultOutput_unparsedArgs_nullAmountsAndParserReason_test() {
        final CalculateChangeArgs args = CalculateChangeArgs.createIntentionallyInvalidArgs();
        final IllegalArgumentException parseFailure = new IllegalArgumentException("not a number");
        args.addInputArgsException(new ParseFailureException(parseFailure));
        final CalculateChangeResult result = this.calculatorFewest.calculate(args);

        final ResultOutput output = this.outputModelMapper.mapToResultOutput(result, Locale.US);

        MatcherAssert.assertThat(output.owed(), nullValue());
        MatcherAssert.assertThat(output.tendered(), nullValue());
        final ErrorOutput parserReason =
                new ErrorOutput("ParseFailureException", "could not parse the owed value", true);
        MatcherAssert.assertThat(output.errors(), contains(parserReason));
    }

    /**
     * Args that hold only the marker fall back to the result's own exceptions, so a failed row never shows an empty
     * list: the calculator's failure wrapper, then the marker, taken out of the compound exception between them.
     */
    @Test
    public void mapToResultOutput_markerOnly_resultExceptions_test() {
        final CalculateChangeArgs args = CalculateChangeArgs.createIntentionallyInvalidArgs();
        final CalculateChangeResult result = this.calculatorFewest.calculate(args);

        final ResultOutput output = this.outputModelMapper.mapToResultOutput(result, Locale.US);

        final List<String> types = output
                .errors()
                .stream()
                .map(ErrorOutput::type)
                .toList()
                ;
        MatcherAssert.assertThat(
                types,
                contains("InvalidCalculateChangeArgsFailureException", "IntentionallyInvalidArgsException"));
    }

    /**
     * The document is written as the README's JSON output files section shows: these keys, in this order, the
     * amounts as text and the count as a number.
     */
    @Test
    public void resultsDocument_writtenAsJson_test() {
        final CalculateChangeResult result = this.eurResult(300, 550);
        final CalculateChangeResultsWriter.ResultsDocument document =
                this.outputModelMapper.mapToResultsDocument(List.of(result), Locale.US);

        final ObjectWriter objectWriter = this.objectMapper.writerWithDefaultPrettyPrinter();
        final String json = objectWriter.writeValueAsString(document);

        assertInOrder(json, List.of(
                "\"outputLocale\" : \"en-US\"",
                "\"results\" : [ {",
                "\"id\" : \"" + result.getUuid() + "\"",
                "\"calculator\" : \"FEWEST\"",
                "\"owed\" : \"€3.00 (EUR)\"",
                "\"tendered\" : \"€5.50 (EUR)\"",
                "\"change\" : \"€2.50 (EUR)\"",
                "\"pieces\" : [ {",
                "\"name\" : \"two euro coin\"",
                "\"value\" : \"€2.00 (EUR)\"",
                "\"count\" : 1",
                "\"errors\" : [ ]"));
    }

    /**
     * Asserts that each of {@code parts} occurs in {@code text}, each after the one before it.
     *
     * @param text The text to search.
     * @param parts The parts, in the order they must occur.
     */
    private static void assertInOrder(final String text, final List<String> parts) {
        int from = 0;
        for (final String part : parts) {
            final int index = text.indexOf(part, from);
            MatcherAssert.assertThat("expected after index " + from + ": " + part, index >= 0, equalTo(true));
            from = index + part.length();
        }
    }

    /**
     * A FEWEST result for an EUR owed and tendered pair, validated as the workflow would.
     *
     * @param owedCents The owed amount in cents, e.g. 300 for 3.00 EUR.
     * @param tenderedCents The tendered amount in cents.
     *
     * @return The result.
     */
    private CalculateChangeResult eurResult(final long owedCents, final long tenderedCents) {
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(eur(owedCents))
                .tendered(eur(tenderedCents))
                .build()
                ;
        return this.calculatorFewest.calculate(args);
    }

    /**
     * An EUR amount.
     *
     * @param cents The amount in cents, e.g. 250 for 2.50 EUR.
     *
     * @return The amount.
     */
    private static CurrencyValue eur(final long cents) {
        return CurrencyValue.builder()
                .currencyCode("EUR")
                .unitValueAsLong(cents)
                .build()
                ;
    }

    /**
     * Stands for a parser's reason, e.g. an owed value that is not a number: invalid input, as the parsers' reasons are.
     */
    private static final class ParseFailureException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ParseFailureException(final Throwable cause) {
            super("could not parse the owed value", cause);
        }
    }
}
