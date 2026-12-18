/**
 * The coins and notes of each currency, and how change is made from them.
 * <ul>
 *   <li>{@link PhysicalSetMap}: every currency's pieces, loaded from the {@code physical_sets} JSON files
 *   by {@link PhysicalSetConfigParser}.</li>
 *   <li>The converters, which choose the pieces for an amount: {@link PhysicalConverterFewest},
 *   {@link PhysicalConverterMost} and {@link PhysicalConverterRandom}, on
 *   {@link PhysicalConverterBase}.</li>
 *   <li>The fewest-pieces algorithm, package-private behind {@link PhysicalConverterFewest}: a greedy
 *   pass when the set is canonical, otherwise lookup tables; see below.</li>
 * </ul>
 * <p>
 * <b>Why fewest pieces needs more than one method.</b> The obvious method, always taking the largest piece that fits
 * ("greedy"), gives the fewest pieces only for a <i>canonical</i> set. Most real currencies are canonical, e.g. USD:
 * 41 cents is a quarter, a dime, a nickel and a penny, and no 3 coins make 41 cents. A few are not, e.g. TJS, which
 * has both a 20 and a 25 diram coin: greedy gives 40 dirams as 25 + 10 + 5 (3 pieces), while the fewest is 20 + 20
 * (2 pieces).
 * <p>
 * So when {@link PhysicalSetMap} loads a set, {@link PearsonCanonicalCheck} (Pearson's polynomial-time test) decides
 * once whether it is canonical, and {@link FewestPieces#create(java.util.SortedSet)} picks the method:
 * {@link GreedyFewest} for a canonical set, or {@link TableFewest}, with tables built at load, for a non-canonical
 * one. Either way, converting a value costs about the same however large the value is.
 */
package com.example.cashregister.core.physical;
