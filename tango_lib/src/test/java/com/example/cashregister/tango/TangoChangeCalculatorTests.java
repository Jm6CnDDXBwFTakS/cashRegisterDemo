package com.example.cashregister.tango;

import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.calc.CalculateChangeWorkflowRunner;
import com.example.cashregister.core.input.InputStreamTranslatorResourceName;
import com.example.cashregister.core.money.CurrencySumUtils;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.money.UnitValue;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.SortedMultiSet;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.util.List;

import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.collection.IsEmptyCollection.empty;
import static org.hamcrest.collection.IsIterableContainingInOrder.contains;
import static org.hamcrest.core.IsEqual.equalTo;

/**
 * Tests of {@link TangoChangeCalculator}, which picks the random or the fewest converter for each row; the tests run
 * it through the workflow, as the applications do. Runs in the Spring context from {@link TestConfig}.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = TestConfig.class)
public class TangoChangeCalculatorTests {
    /**
     * How many times {@link #assertDifferentMultiSetFound(String)} repeats a calculation in search of a different set
     * of pieces: far more than a random converter needs, yet bounded, so a calculator that stopped using the random
     * converter fails the test instead of looping forever.
     */
    private static final int TRIES = 1_000;

    @Autowired
    private TangoInputParser inputParser;

    private final InputStreamTranslatorResourceName inputTranslator = new InputStreamTranslatorResourceName();

    @Autowired
    private TangoChangeCalculator changeCalculator;

    @Autowired
    private CalculateChangeWorkflowRunner calculateChangeWorkflowRunner;

    /**
     * The Tango settings; a test sets the random change divisor, and the override is removed after each test.
     */
    @Autowired
    private TangoProperties tangoProperties;

    /**
     * Removes the random change divisor a test set, so the next test has the configured {@code 3} again.
     */
    @AfterEach
    public void after() {
        this.tangoProperties.removeSystemPropertiesOverrides();
    }

    /**
     * A file of mixed inputs, this module's test resource {@code mixed_input.txt} (a copy of the desktop sample), gives
     * one result per line, in order, and a bad line fails only its own row:
     * <ol>
     *   <li>{@code 2.12,2.00}: fails, less tendered than owed.</li>
     *   <li>a blank line: fails.</li>
     *   <li>{@code 1.97,2.00}: 0.03 of change, by the fewest converter (197 is not divisible by 3): three pennies.</li>
     *   <li>{@code 3.33,5.00}: 1.67 of change, by the random converter (333 is divisible by 3), so only the sum is
     *   known.</li>
     *   <li>{@code onlyOneToken}: fails, one value where two are needed.</li>
     *   <li>{@code NaN,NaN}: fails, not amounts.</li>
     * </ol>
     */
    @Test
    public void runWorkflow_mixedInput_oneResultPerLine_test() {
        final String resourceName = "/com/example/cashregister/tango/input/mixed_input.txt";
        final List<CalculateChangeResult> resultList = this.runWorkflow(resourceName);
        MatcherAssert.assertThat(resultList, hasSize(6));
        final List<Boolean> successfulList = resultList
                .stream()
                .map((final CalculateChangeResult result) -> {
                    return result.isSuccessful();
                })
                .toList()
                ;
        MatcherAssert.assertThat(successfulList, contains(false, false, true, true, false, false));

        final SortedMultiSet<PhysicalCurrency> penniesMultiSet = resultList.get(2).getOutputChangeMultiSet();
        final CurrencyValue penniesSum = CurrencySumUtils.sumPhysicalCurrency(penniesMultiSet);
        MatcherAssert.assertThat(penniesMultiSet, hasSize(3));
        MatcherAssert.assertThat(penniesSum.getUnitValue(), equalTo(UnitValue.valueOf(3)));

        final SortedMultiSet<PhysicalCurrency> randomMultiSet = resultList.get(3).getOutputChangeMultiSet();
        final CurrencyValue randomSum = CurrencySumUtils.sumPhysicalCurrency(randomMultiSet);
        MatcherAssert.assertThat(randomSum.getUnitValue(), equalTo(UnitValue.valueOf(167)));
    }

    /**
     * The Tango change calculator uses the random converter when the owed value is divisible by the random change
     * divisor ({@code 3}, as {@code tango.properties} configures it): repeating the calculation soon gives a different
     * set of pieces, and every set adds up to the change.
     * <p>
     * The search for a different set is bounded; see {@link #TRIES}.
     */
    @Test
    public void runWorkflow_usingRandomConverter_test() {
        final String resourceName = "/com/example/cashregister/tango/input/will_use_random_converter.txt";
        final List<CalculateChangeResult> firstResultList = this.runWorkflow(resourceName);
        MatcherAssert.assertThat(firstResultList, hasSize(1));
        MatcherAssert.assertThat(firstResultList.get(0).isSuccessful(), equalTo(true));

        this.assertDifferentMultiSetFound(resourceName);

        for (int i = 0; i < 1_000; i++) {
            final List<CalculateChangeResult> resultList = this.runWorkflow(resourceName);
            final SortedMultiSet<PhysicalCurrency> changeMultiSet = resultList.get(0).getOutputChangeMultiSet();
            final CurrencyValue sum = CurrencySumUtils.sumPhysicalCurrency(changeMultiSet);

            MatcherAssert.assertThat(sum.getUnitValue(), equalTo(UnitValue.valueOf(1993)));
        }
    }

    /**
     * The Tango change calculator uses the fewest converter when the owed value is not divisible by the random change
     * divisor ({@code 3}, as {@code tango.properties} configures it).
     */
    @Test
    public void runWorkflow_usingFewestConverter_test() {
        final String resourceName = "/com/example/cashregister/tango/input/will_use_fewest_converter.txt";
        final List<CalculateChangeResult> firstResultList = this.runWorkflow(resourceName);
        MatcherAssert.assertThat(firstResultList, hasSize(1));
        MatcherAssert.assertThat(firstResultList.get(0).isSuccessful(), equalTo(true));

        for (int i = 0; i < 1_000; i++) {
            final List<CalculateChangeResult> resultList = this.runWorkflow(resourceName);
            final SortedMultiSet<PhysicalCurrency> changeMultiSet = resultList.get(0).getOutputChangeMultiSet();
            final CurrencyValue sum = CurrencySumUtils.sumPhysicalCurrency(changeMultiSet);
            MatcherAssert.assertThat(changeMultiSet, hasSize(15));
            MatcherAssert.assertThat(sum.getUnitValue(), equalTo(UnitValue.valueOf(1999)));
        }
    }

    /**
     * Exact change in a batch: the owed value 1.00 is not divisible by the random change divisor (fewest converter),
     * 3.00 is (random converter), and the third line needs one dollar of change. All three lines succeed, the
     * exact-change lines with empty change, so one exact-change line does not fail the other lines of the file.
     */
    @Test
    public void runWorkflow_exactChange_test() {
        final String resourceName = "/com/example/cashregister/tango/input/exact_change.txt";
        final List<CalculateChangeResult> resultList = this.runWorkflow(resourceName);
        MatcherAssert.assertThat(resultList, hasSize(3));
        for (final CalculateChangeResult result : resultList) {
            MatcherAssert.assertThat(result.isSuccessful(), equalTo(true));
        }
        MatcherAssert.assertThat(resultList.get(0).getOutputChangeMultiSet(), empty());
        MatcherAssert.assertThat(resultList.get(1).getOutputChangeMultiSet(), empty());
        MatcherAssert.assertThat(resultList.get(2).getOutputChangeMultiSet(), hasSize(1));
    }

    /**
     * The calculator reads the divisor from {@link TangoProperties}, rather than assuming {@code 3}: with the divisor
     * set to {@code 7}, an owed 0.07 (7 cents, not divisible by 3) gets random change, so repeating it soon gives a
     * different set of pieces, while an owed 0.03 (3 cents, not divisible by 7) gets the fewest pieces, the same set
     * every time.
     */
    @Test
    public void runWorkflow_configuredDivisor_test() {
        this.tangoProperties.setRandomChangeDivisor(7);

        final String randomResourceName = "/com/example/cashregister/tango/input/divisible_by_seven.txt";
        this.assertDifferentMultiSetFound(randomResourceName);

        final String fewestResourceName = "/com/example/cashregister/tango/input/not_divisible_by_seven.txt";
        final List<CalculateChangeResult> firstFewestResultList = this.runWorkflow(fewestResourceName);
        final SortedMultiSet<PhysicalCurrency> firstFewestMultiSet =
                firstFewestResultList.get(0).getOutputChangeMultiSet();
        for (int i = 0; i < 100; i++) {
            final List<CalculateChangeResult> resultList = this.runWorkflow(fewestResourceName);
            final SortedMultiSet<PhysicalCurrency> changeMultiSet = resultList.get(0).getOutputChangeMultiSet();
            final boolean isSameMultiSet = CollectionUtils.isEqualCollection(changeMultiSet, firstFewestMultiSet);
            MatcherAssert.assertThat(isSameMultiSet, equalTo(true));
        }
    }

    /**
     * Asserts that repeating the calculation of a one-line resource gives, within {@link #TRIES} tries, a set of pieces
     * different from the first one, i.e. that the random converter was used.
     *
     * @param resourceName The resource, one line whose owed value is divisible by the random change divisor.
     */
    private void assertDifferentMultiSetFound(final String resourceName) {
        final List<CalculateChangeResult> firstResultList = this.runWorkflow(resourceName);
        final SortedMultiSet<PhysicalCurrency> firstMultiSet = firstResultList.get(0).getOutputChangeMultiSet();
        boolean foundDifferentMultiSet = false;
        for (int attempt = 0; attempt < TRIES && ! foundDifferentMultiSet; attempt++) {
            final List<CalculateChangeResult> anotherResultList = this.runWorkflow(resourceName);
            final SortedMultiSet<PhysicalCurrency> anotherMultiSet = anotherResultList.get(0).getOutputChangeMultiSet();
            foundDifferentMultiSet = ! CollectionUtils.isEqualCollection(anotherMultiSet, firstMultiSet);
        }
        final String reason = "no different set of pieces in " + TRIES + " tries";
        MatcherAssert.assertThat(reason, foundDifferentMultiSet, equalTo(true));
    }

    private List<CalculateChangeResult> runWorkflow(final String resourceName) {
        final List<CalculateChangeResult> resultList =
                this.calculateChangeWorkflowRunner.runWorkflow(
                        resourceName,
                        this.inputTranslator,
                        this.inputParser,
                        this.changeCalculator);
        return resultList;
    }
}
