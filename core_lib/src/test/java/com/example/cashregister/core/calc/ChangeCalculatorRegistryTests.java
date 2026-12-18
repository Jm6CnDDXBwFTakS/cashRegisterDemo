package com.example.cashregister.core.calc;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNot.not;
import static org.hamcrest.core.IsSame.sameInstance;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link ChangeCalculatorRegistry} in the {@code core_lib} context, which has the three core calculators;
 * {@code tango_lib}'s tests check that its context adds {@code TANGO}.
 */
@SpringBootTest(classes = TestConfig.class)
public class ChangeCalculatorRegistryTests {
    @Autowired
    private ChangeCalculatorRegistry registry;

    @Autowired
    private ChangeCalculatorFewest fewest;

    @Autowired
    private ChangeCalculatorMost most;

    @Autowired
    private ChangeCalculatorRandom random;

    /**
     * The registry lists every calculator bean of the context by name, sorted.
     */
    @Test
    public void getNames_test() {
        MatcherAssert.assertThat(this.registry.getNames(), equalTo(List.of("FEWEST", "MOST", "RANDOM")));
    }

    /**
     * Each name gives that calculator's bean.
     */
    @Test
    public void get_test() {
        MatcherAssert.assertThat(this.registry.get(ChangeCalculatorFewest.NAME), sameInstance(this.fewest));
        MatcherAssert.assertThat(this.registry.get(ChangeCalculatorMost.NAME), sameInstance(this.most));
        MatcherAssert.assertThat(this.registry.get(ChangeCalculatorRandom.NAME), sameInstance(this.random));
    }

    /**
     * A name no calculator has fails with {@link ChangeCalculatorRegistry.GetUnknownNameException}, whose message
     * lists the names there are. Names are matched exactly, so the lower-case {@code fewest} is unknown too.
     */
    @Test
    public void get_unknownName_GetUnknownNameException_test() {
        final ChangeCalculatorRegistry.GetUnknownNameException exception = assertThrows(
                ChangeCalculatorRegistry.GetUnknownNameException.class,
                () -> {
                    this.registry.get("BOGUS");
                });
        MatcherAssert.assertThat(
                exception.getMessage(),
                equalTo("unknown change calculator: BOGUS; available: [FEWEST, MOST, RANDOM]"));
        assertThrows(ChangeCalculatorRegistry.GetUnknownNameException.class, () -> {
            this.registry.get("fewest");
        });
    }

    /**
     * Two calculators with the same name are rejected when the registry is created, naming both classes; here the
     * same bean is passed twice.
     */
    @Test
    public void constructor_duplicateName_ConstructorDuplicateNameException_test() {
        final ChangeCalculatorRegistry.ConstructorDuplicateNameException exception = assertThrows(
                ChangeCalculatorRegistry.ConstructorDuplicateNameException.class,
                () -> {
                    new ChangeCalculatorRegistry(List.of(this.fewest, this.fewest));
                });
        final String className = ChangeCalculatorFewest.class.getName();
        MatcherAssert.assertThat(
                exception.getMessage(),
                equalTo("two change calculators have the name FEWEST: " + className + " and " + className));
    }

    /**
     * A {@code null} name is a programming error, reported as a project exception rather than a bare
     * {@link NullPointerException} from the sorted map; not invalid input.
     */
    @Test
    public void get_null_GetNullNameException_test() {
        final ChangeCalculatorRegistry.GetNullNameException exception = assertThrows(
                ChangeCalculatorRegistry.GetNullNameException.class,
                () -> {
                    this.registry.get(null);
                });
        MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
    }

    /**
     * A calculator with no name is a programming error, reported when the registry is created.
     */
    @Test
    public void constructor_nullName_ConstructorNullNameException_test() {
        final ChangeCalculatorBase unnamed = Mockito.mock(ChangeCalculatorBase.class);
        assertThrows(ChangeCalculatorRegistry.ConstructorNullNameException.class, () -> {
            new ChangeCalculatorRegistry(List.of(unnamed));
        });
    }
}
