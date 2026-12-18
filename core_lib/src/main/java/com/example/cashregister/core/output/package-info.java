/**
 * The last step of the pipeline (see {@link com.example.cashregister.core.calc}): turning results into plain output
 * data, {@link ResultOutput} with its {@link PieceOutput} list, and writing them as JSON with
 * {@link CalculateChangeResultsWriter}. Amounts are written in the output locale, e.g. {@code "€2.50 (EUR)"}.
 */
package com.example.cashregister.core.output;
