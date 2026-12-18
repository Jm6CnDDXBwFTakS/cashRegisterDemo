/**
 * Tango: the project's first input format and change rule, built on core_lib.
 * <ul>
 *   <li>Input ({@link TangoInputParser}): a text file with one {@code owed,tendered} pair per line, e.g.
 *   {@code 2.12,3.00}, in the configured currency and input locale.</li>
 *   <li>Rule ({@link TangoChangeCalculator}): change in the fewest pieces, except when the owed amount in minor units
 *   is divisible by the random change divisor ({@link TangoProperties}, 3 by default); then a random mix of pieces.
 *   </li>
 *   <li>Output ({@link TangoResultsWriter}): one line of pieces per input line, e.g.
 *   {@code [quarter [$0.25 (USD)]:3, dime [$0.10 (USD)]:1, penny [$0.01 (USD)]:3]}, and an error details file with
 *   the failed lines in the JSON output format.</li>
 * </ul>
 */
package com.example.cashregister.tango;
