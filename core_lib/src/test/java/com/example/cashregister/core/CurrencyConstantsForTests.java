package com.example.cashregister.core;

import java.util.Currency;

/**
 * Currency constants shared by the tests, so they need not look them up each time.
 */
public final class CurrencyConstantsForTests {
    /**
     * The euro.
     */
    public static final Currency EUR_CURRENCY = Currency.getInstance("EUR");
    /**
     * The US dollar.
     */
    public static final Currency USD_CURRENCY = Currency.getInstance("USD");
}
