package com.example.cashregister.core;

import com.example.cashregister.core.money.PhysicalCurrency;

/**
 * Physical currency pieces shared by the tests; each is built from a value in
 * {@link CurrencyValueConstantsForTests}.
 */
public class PhysicalConstantsForTests {
    /**
     * The US penny, one cent.
     */
    public static final PhysicalCurrency USD_PENNY_PHYSICAL;
    /**
     * The US nickel, five cents.
     */
    public static final PhysicalCurrency USD_NICKEL_PHYSICAL;
    /**
     * The euro one cent coin.
     */
    public static final PhysicalCurrency EUR_ONE_CENT_COIN_PHYSICAL;

    static {
        USD_PENNY_PHYSICAL = PhysicalCurrency.builder()
                .currencyValue(CurrencyValueConstantsForTests.USD_PENNY_VALUE)
                .name("penny")
                .build()
                ;
    }

    static {
        USD_NICKEL_PHYSICAL = PhysicalCurrency.builder()
                .currencyValue(CurrencyValueConstantsForTests.USD_NICKEL_VALUE)
                .name("nickel")
                .build()
                ;
    }

    static {
        EUR_ONE_CENT_COIN_PHYSICAL = PhysicalCurrency.builder()
                .currencyValue(CurrencyValueConstantsForTests.EUR_ONE_CENT_COIN_VALUE)
                .name("one cent coin")
                .build()
                ;
    }
}
