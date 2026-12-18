package com.example.cashregister.core.output;

import com.example.cashregister.core.calc.CalculateChangeResult;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Maps calculate change results to their output models, the plain data the JSON output is written from: a
 * {@link ResultOutput} per result, in a {@link CalculateChangeResultsWriter.ResultsDocument} for a whole output.
 * <p>
 * The output locale is given here, once, and used both to format every amount and as the document's
 * {@code outputLocale}, so the two always match. Example: {@code mapToResultsDocument(results, Locale.FRANCE)} gives
 * {@code "outputLocale" : "fr-FR"} and amounts such as {@code "2,50 € (EUR)"}.
 * <p>
 * Each mapping is plain Java ({@link ResultOutput}'s factory). This class is a Spring bean, rather than static
 * methods, so that tests can spy on it to make a write fail. A failure is not wrapped: the caller gets the exception
 * of the result that failed.
 */
@Component(OutputModelMapper.QUALIFIER)
public final class OutputModelMapper {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.output.OutputModelMapper";

    /**
     * Creates the one instance; only Spring calls it.
     */
    private OutputModelMapper() {
    }

    /**
     * Maps calculate change results to the document the results writers write, the results in the same order.
     *
     * @param results The calculate change results.
     * @param outputLocale The locale to format the amounts in, named in the document.
     *
     * @return The document.
     */
    public CalculateChangeResultsWriter.ResultsDocument mapToResultsDocument(
            final Collection<CalculateChangeResult> results,
            final Locale outputLocale) {
        final List<ResultOutput> resultOutputs = results
                .stream()
                .map((final CalculateChangeResult result) -> {
                    return ResultOutput.of(result, outputLocale);
                })
                .toList()
                ;
        final String outputLocaleLanguageTag = outputLocale.toLanguageTag();
        return new CalculateChangeResultsWriter.ResultsDocument(outputLocaleLanguageTag, resultOutputs);
    }

    /**
     * Maps one calculate change result to its output model; e.g. for the REPL, which prints each successful result as
     * it is calculated, with the output locale on a line of its own.
     *
     * @param result The calculate change result.
     * @param outputLocale The locale to format the amounts in.
     *
     * @return The result's output model.
     */
    public ResultOutput mapToResultOutput(final CalculateChangeResult result, final Locale outputLocale) {
        return ResultOutput.of(result, outputLocale);
    }
}
