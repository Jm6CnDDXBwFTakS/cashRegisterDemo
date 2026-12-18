package com.example.cashregister.core.config;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.input.CalculateChangeArgsValidator;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.physical.PhysicalSetMap;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.Currency;
import java.util.Locale;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.StringContains.containsString;

/**
 * Tests that each Spring context has its own settings: a setting changed in one context does not change another
 * context in the same JVM, as it would if the setters wrote JVM System properties.
 * <p>
 * Two extra contexts are started from the same configuration, as two applications in one server would be.
 */
@SpringBootTest(classes = TestConfig.class)
public class CashRegisterPropertiesContextTests {
    /**
     * Settings changed in one context stay in that context, and a component of a context, here the validator's
     * error message, uses the settings of its own context.
     */
    @Test
    public void settings_separatePerContext_test() {
        try (final ConfigurableApplicationContext first = this.startContext();
             final ConfigurableApplicationContext second = this.startContext()) {
            final CashRegisterProperties firstProperties = first.getBean(CashRegisterProperties.class);
            final CashRegisterProperties secondProperties = second.getBean(CashRegisterProperties.class);

            firstProperties.setCurrencyCode("EUR");
            firstProperties.setOutputLocaleLanguageTag("fr-FR");
            secondProperties.setCurrencyCode("USD");
            secondProperties.setOutputLocaleLanguageTag("en-US");

            MatcherAssert.assertThat(firstProperties.getCurrency(), equalTo(Currency.getInstance("EUR")));
            MatcherAssert.assertThat(firstProperties.getOutputLocale(), equalTo(Locale.FRANCE));
            MatcherAssert.assertThat(secondProperties.getCurrency(), equalTo(Currency.getInstance("USD")));
            MatcherAssert.assertThat(secondProperties.getOutputLocale(), equalTo(Locale.US));

            /* FJD 0.13 cannot be paid with Fiji's coins, the smallest being 5 cents, so the first context's validator
                records an error message written in the first context's output locale, not in that of the context
                started last */
            final CalculateChangeArgsValidator firstValidator = first.getBean(CalculateChangeArgsValidator.class);
            final CurrencyValue thirteenCents = CurrencyValue.builder()
                    .currencyCode("FJD")
                    .unitValueAsLong(13)
                    .build()
                    ;
            final String message = this.notDivisibleMessage(firstValidator, thirteenCents);
            MatcherAssert.assertThat(message, containsString(thirteenCents.toString(Locale.FRANCE)));
        }
    }

    /**
     * Starts another context from the test configuration, without a web server.
     *
     * @return The started context.
     */
    private ConfigurableApplicationContext startContext() {
        return new SpringApplicationBuilder(TestConfig.class)
                .web(WebApplicationType.NONE)
                .logStartupInfo(false)
                .run()
                ;
    }

    /**
     * Validates args whose values cannot be given in the available pieces, and returns the message of the reason the
     * validator records for it.
     *
     * @param validator The validator of one context.
     * @param currencyValue The value, both owed and tendered; not a multiple of its currency's smallest piece.
     *
     * @return The message of the recorded {@link PhysicalSetMap.CheckRepresentationNotDivisibleException}.
     */
    private String notDivisibleMessage(
            final CalculateChangeArgsValidator validator,
            final CurrencyValue currencyValue) {
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(currencyValue)
                .tendered(currencyValue)
                .build()
                ;
        validator.validate(args);
        return args.getInputArgsExceptionList()
                .stream()
                .filter(PhysicalSetMap.CheckRepresentationNotDivisibleException.class::isInstance)
                .findFirst()
                .orElseThrow()
                .getMessage()
                ;
    }
}
