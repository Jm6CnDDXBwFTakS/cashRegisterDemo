package com.example.cashregister.core;

import com.example.cashregister.core.money.CurrencyValue;

import static com.example.cashregister.core.CurrencyConstantsForTests.EUR_CURRENCY;
import static com.example.cashregister.core.CurrencyConstantsForTests.USD_CURRENCY;

/**
 * Currency values shared by the tests, as minor units: e.g. {@link #USD_DOLLAR_VALUE} is 100 US cents.
 */
public class CurrencyValueConstantsForTests {
    /**
     * One US cent.
     */
    public static final CurrencyValue USD_PENNY_VALUE = CurrencyValue.builder().unitValueAsLong(1).currency(USD_CURRENCY).build();
    /**
     * Five US cents.
     */
    public static final CurrencyValue USD_NICKEL_VALUE = CurrencyValue.builder().unitValueAsLong(5).currency(USD_CURRENCY).build();
    /**
     * One US dollar, as 100 cents.
     */
    public static final CurrencyValue USD_DOLLAR_VALUE = CurrencyValue.builder().unitValueAsLong(100).currency(USD_CURRENCY).build();
    /**
     * One euro cent.
     */
    public static final CurrencyValue EUR_ONE_CENT_COIN_VALUE = CurrencyValue.builder().unitValueAsLong(1).currency(EUR_CURRENCY).build();
}
