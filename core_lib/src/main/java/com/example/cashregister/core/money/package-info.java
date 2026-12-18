/**
 * Money values:
 * <ul>
 *   <li>{@link CurrencyValue}: an amount, e.g. {@code $4.35 (USD)}: a currency and a {@link UnitValue}, the count of
 *   minor units (435 cents).</li>
 *   <li>{@link PhysicalCurrency}: one coin or note, e.g. a quarter; {@link PhysicalCurrencyFormat} writes a collection
 *   of them, e.g. {@code [quarter [$0.25 (USD)]:2, dime [$0.10 (USD)]:1]}.</li>
 * </ul>
 * The first of the core domain packages, so it depends only on {@code shared}; see
 * {@link com.example.cashregister.core.calc} for the pipeline.
 */
package com.example.cashregister.core.money;
