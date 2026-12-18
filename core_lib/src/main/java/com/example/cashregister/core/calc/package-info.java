/**
 * Calculates change: from an input such as a JSON file to the coins and notes to give back.
 * <p>
 * The pipeline, run by {@link CalculateChangeWorkflowRunner}:
 * <ol>
 *   <li>An input translator ({@link com.example.cashregister.core.input.InputTranslatorBase}) turns the input into what
 *   a parser reads, e.g. a file name into an {@code InputStream}.</li>
 *   <li>An input parser ({@link com.example.cashregister.core.input.InputParserBase}, e.g.
 *   {@link com.example.cashregister.core.input.JsonInputParser}) reads it into
 *   {@link com.example.cashregister.core.input.CalculateChangeArgs}, one per row: owed and tendered.</li>
 *   <li>{@link com.example.cashregister.core.input.CalculateChangeArgsValidator}, run by the parser, records in each
 *   args why it is invalid, if it is, e.g. tendered less than owed.</li>
 *   <li>A change calculator ({@link ChangeCalculatorBase}) gives each row a {@link CalculateChangeResult}, choosing the
 *   pieces with a {@link com.example.cashregister.core.physical.PhysicalConverterBase}: the fewest, the most or a
 *   random mix.</li>
 *   <li>The caller writes the results, e.g. as JSON with
 *   {@link com.example.cashregister.core.output.CalculateChangeResultsWriter}, which first turns each into plain output
 *   data, a {@link com.example.cashregister.core.output.ResultOutput}, with
 *   {@link com.example.cashregister.core.output.OutputModelMapper}.</li>
 * </ol>
 * The core packages, each depending only on those listed before it (checked by the build's architecture tests):
 * {@code shared} (no domain), {@code money}, {@code config}, {@code physical}, {@code input}, {@code calc},
 * {@code output}.
 */
package com.example.cashregister.core.calc;
