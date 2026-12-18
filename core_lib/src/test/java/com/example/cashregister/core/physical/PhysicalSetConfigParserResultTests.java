package com.example.cashregister.core.physical;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static com.example.cashregister.core.CurrencyConstantsForTests.USD_CURRENCY;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of the failure paths of {@link PhysicalSetConfigParserResult}, built from configs that are missing or empty.
 * <p>
 * Uses {@link com.example.cashregister.core.TestConfig}, though no bean is needed.
 */
@SpringBootTest(classes = TestConfig.class)
public class PhysicalSetConfigParserResultTests {
    /**
     * A {@code null} config is not loaded.
     */
    @Test
    public void isLoaded_fromPhysicalSetConfigWithNull_test() {
        final PhysicalSetConfigParserResult result = PhysicalSetConfigParserResult.fromPhysicalSetConfig(null, null);

        boolean actual = result.isLoaded();
        MatcherAssert.assertThat(actual, equalTo(false));
    }

    /**
     * A config whose currency is {@code null} is not loaded.
     */
    @Test
    public void isLoaded_fromPhysicalSetConfigWithNullCurrency_test() {
        final PhysicalSetConfig config = new PhysicalSetConfig();
        config.setCurrency(null);

        final PhysicalSetConfigParserResult result = PhysicalSetConfigParserResult.fromPhysicalSetConfig(config, null);

        boolean actual = result.isLoaded();
        MatcherAssert.assertThat(actual, equalTo(false));
    }

    /**
     * A config with a currency but no pieces is not loaded.
     */
    @Test
    public void isLoaded_fromPhysicalSetConfigWithZeroPieces_test() {
        final PhysicalSetConfig config = new PhysicalSetConfig();
        config.setCurrency(USD_CURRENCY);
        final PhysicalSetConfigParserResult result = PhysicalSetConfigParserResult.fromPhysicalSetConfig(config, null);

        boolean actual = result.isLoaded();
        MatcherAssert.assertThat(actual, equalTo(false));
    }

    /**
     * A config whose pieces are {@code null}, as JSON with {@code "pieces": null} gives, is not
     * loaded; it is reported as not loaded rather than throwing a {@link NullPointerException}.
     */
    @Test
    public void isLoaded_fromPhysicalSetConfigWithNullPieces_test() {
        final PhysicalSetConfig config = new PhysicalSetConfig();
        config.setCurrency(USD_CURRENCY);
        config.setPieces(null);
        final PhysicalSetConfigParserResult result = PhysicalSetConfigParserResult.fromPhysicalSetConfig(config, null);

        final boolean actual = result.isLoaded();
        MatcherAssert.assertThat(actual, equalTo(false));
    }

    /**
     * When loading failed, data validation does not succeed either.
     */
    @Test
    public void isDataValidationSuccessful_whenJsonValidationNotSuccessful_test() {
        final PhysicalSetConfigParserResult result = PhysicalSetConfigParserResult.fromPhysicalSetConfig(null, null);
        boolean actual = result.isDataValidationSuccessful();
        MatcherAssert.assertThat(actual, equalTo(false));
    }

    /**
     * Asking for the config of a failed parse (from {@code null}) throws a
     * {@code QueryPhysicalSetConfigNotPresentException}
     * instead of returning nothing.
     */
    @Test
    public void queryPhysicalSetConfig_QueryPhysicalSetConfigNotPresentException_test() {
        assertThrows(PhysicalSetConfigParserResult.QueryPhysicalSetConfigNotPresentException.class, () -> {
            final PhysicalSetConfigParserResult result = PhysicalSetConfigParserResult.fromPhysicalSetConfig(null, null);
            result.queryPhysicalSetConfig();
        });
    }

    /**
     * Asking for the currency of a failed parse (from {@code null}) throws a {@code QueryCurrencyNotPresentException}
     * instead of returning nothing.
     */
    @Test
    public void queryCurrency_QueryCurrencyNotPresentException_test() {
        assertThrows(PhysicalSetConfigParserResult.QueryCurrencyNotPresentException.class, () -> {
            final PhysicalSetConfigParserResult result = PhysicalSetConfigParserResult.fromPhysicalSetConfig(null, null);
            result.queryCurrency();
        });
    }
}
