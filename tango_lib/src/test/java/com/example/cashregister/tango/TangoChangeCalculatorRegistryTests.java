package com.example.cashregister.tango;

import com.example.cashregister.core.calc.ChangeCalculatorRegistry;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.util.List;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsSame.sameInstance;

/**
 * Checks that an application context which scans {@code tango_lib} gets {@link TangoChangeCalculator} in its
 * {@link ChangeCalculatorRegistry} with no change to {@code core_lib}: the registry collects every calculator bean.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = TestConfig.class)
public class TangoChangeCalculatorRegistryTests {
    @Autowired
    private ChangeCalculatorRegistry registry;

    @Autowired
    private TangoChangeCalculator tangoChangeCalculator;

    /**
     * {@code TANGO} joins the three core calculators, and gives the Tango calculator bean.
     */
    @Test
    public void registry_includesTango_test() {
        MatcherAssert.assertThat(this.registry.getNames(), equalTo(List.of("FEWEST", "MOST", "RANDOM", "TANGO")));
        final Object tango = this.registry.get(TangoChangeCalculator.NAME);
        MatcherAssert.assertThat(tango, sameInstance(this.tangoChangeCalculator));
    }
}
