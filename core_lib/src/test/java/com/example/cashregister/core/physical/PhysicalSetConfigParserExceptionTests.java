package com.example.cashregister.core.physical;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.money.UnitValue;
import com.example.cashregister.core.shared.TestUtils;
import com.example.cashregister.core.shared.exceptions.CompoundExceptionBase;
import com.example.cashregister.core.shared.resources.ResourceStringValidator;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static com.example.cashregister.core.shared.exceptions.OnlyOneException.ForCompoundException.compoundExceptionOnlyOneException;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.collection.IsIterableContainingInAnyOrder.containsInAnyOrder;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests the exceptions {@link PhysicalSetConfigParser#parseResources(String)} throws for bad resource patterns and for
 * bad physical set files. The bad files are under {@code test_physical_sets} in the test resources.
 */
@SpringBootTest(classes = TestConfig.class)
public class PhysicalSetConfigParserExceptionTests {
    @Autowired
    private PhysicalSetConfigParser parser;

    @Autowired
    private TestUtils testUtils;

    /**
     * A blank resource pattern, i.e. {@code null}, empty, or only whitespace such as a space or a tab, is rejected with
     * {@link ResourceStringValidator.ResourceStringIsBlankException} before any resource is looked up.
     *
     * @param locationPattern The blank resource pattern.
     */
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    public void parseResources_blankPattern_ResourceStringIsBlankException_test(final String locationPattern) {
        assertThrows(ResourceStringValidator.ResourceStringIsBlankException.class, () -> {
            this.parser.parseResources(locationPattern);
        });
    }

    /**
     * A resource pattern that is only a full stop is rejected with
     * {@link ResourceStringValidator.ResourceStringIsFullStopException}.
     */
    @Test
    public void parseResources_ResourceStringIsFullStopException_test() {
        assertThrows(ResourceStringValidator.ResourceStringIsFullStopException.class, () -> {
            this.parser.parseResources(".");
        });
    }

    /**
     * A resource name that does not exist fails with
     * {@link PhysicalSetConfigParser.FromResourceGetInputStreamException}, as the only exception of the compound
     * exception thrown.
     */
    @Test
    public void parseResources_FromResourceGetInputStreamException_test() {
        assertThrows(PhysicalSetConfigParser.FromResourceGetInputStreamException.class, () -> {
            try {
                final String nonExistentResourceName = this.testUtils.generateNonExistentResourceName();
                this.parser.parseResources(nonExistentResourceName);
            }
            catch (final CompoundExceptionBase compoundException) {
                MatcherAssert.assertThat(
                        compoundException,
                        compoundExceptionOnlyOneException(PhysicalSetConfigParser.FromResourceGetInputStreamException.class));
                throw (PhysicalSetConfigParser.FromResourceGetInputStreamException) compoundException.getExceptionList().iterator().next();
            }
        });
    }

    /**
     * Two files for the same currency fail with
     * {@link PhysicalSetConfigParserResultCollection.DuplicateCurrencyException}, as the only exception of
     * the compound exception thrown; its message names the currency and both files, so the clash can be found.
     */
    @Test
    public void parseResources_DuplicateCurrencyException_test() {
        assertThrows(PhysicalSetConfigParserResultCollection.DuplicateCurrencyException.class, () -> {
            try {
                this.parser.parseResources("/com/example/cashregister/core/physical/test_physical_sets/duplicate_currency/**/*.json");
            }
            catch (final CompoundExceptionBase compoundException) {
                MatcherAssert.assertThat(
                        compoundException,
                        compoundExceptionOnlyOneException(
                                PhysicalSetConfigParserResultCollection.DuplicateCurrencyException.class));
                final Throwable duplicate = compoundException.getExceptionList().iterator().next();
                MatcherAssert.assertThat(duplicate.getMessage(), containsString("for the currency USD"));
                MatcherAssert.assertThat(duplicate.getMessage(), containsString("USD-1.json"));
                MatcherAssert.assertThat(duplicate.getMessage(), containsString("USD-2.json"));
                throw duplicate;
            }
        });
    }

    /**
     * A duplicate currency does not hide the other broken files: two {@code USD} files and one that cannot be read
     * give one compound exception holding both failures, a
     * {@link PhysicalSetConfigParser.FromResourceReadValueException} and a
     * {@link PhysicalSetConfigParserResultCollection.DuplicateCurrencyException}.
     */
    @Test
    public void parseResources_duplicateCurrencyAndReadValueFail_bothReported_test() {
        final CompoundExceptionBase compoundException = assertThrows(CompoundExceptionBase.class, () -> {
            this.parser.parseResources("/com/example/cashregister/core/physical/test_physical_sets/duplicate_currency_and_read_value_fail/**/*.json");
        });
        final List<Class<?>> exceptionClasses = compoundException.getExceptionList()
                .stream()
                .<Class<?>>map((final Throwable throwable) -> {
                    return throwable.getClass();
                })
                .toList()
                ;
        MatcherAssert.assertThat(exceptionClasses, containsInAnyOrder(
                PhysicalSetConfigParser.FromResourceReadValueException.class,
                PhysicalSetConfigParserResultCollection.DuplicateCurrencyException.class));
    }

    /**
     * A set that lists the same unit value twice fails with
     * {@link PhysicalSetConfigParserResult.DuplicateUnitValueException}, as the only exception of the compound
     * exception thrown.
     */
    @Test
    public void parseResources_DuplicateUnitValueException_test() {
        assertThrows(PhysicalSetConfigParserResult.DuplicateUnitValueException.class, () -> {
            try {
                this.parser.parseResources("/com/example/cashregister/core/physical/test_physical_sets/duplicate_unit_value/**/*.json");
            }
            catch (final CompoundExceptionBase compoundException) {
                MatcherAssert.assertThat(compoundException, compoundExceptionOnlyOneException(PhysicalSetConfigParserResult.DuplicateUnitValueException.class));
                throw (PhysicalSetConfigParserResult.DuplicateUnitValueException) compoundException.getExceptionList().iterator().next();
            }
        });
    }

    /**
     * A file that is not valid JSON for a physical set fails with
     * {@link PhysicalSetConfigParser.FromResourceReadValueException}, as the only exception of the compound exception
     * thrown.
     */
    @Test
    public void parseResources_FromResourceReadValueException_test() {
        assertThrows(PhysicalSetConfigParser.FromResourceReadValueException.class, () -> {
            try {
                this.parser.parseResources("/com/example/cashregister/core/physical/test_physical_sets/read_value_fail/**/*.json");
            }
            catch (final CompoundExceptionBase compoundException) {
                MatcherAssert.assertThat(compoundException,
                        compoundExceptionOnlyOneException(PhysicalSetConfigParser.FromResourceReadValueException.class));
                throw (PhysicalSetConfigParser.FromResourceReadValueException)
                        compoundException.getExceptionList().iterator().next();
            }
        });
    }

    /**
     * A set with a negative unit value cannot be read at all: no negative {@link UnitValue} can be made, so the file
     * fails with {@link PhysicalSetConfigParser.FromResourceReadValueException}, as the only exception of the compound
     * exception thrown, caused by {@link UnitValue.ValueOfBigIntegerNegativeException}.
     */
    @Test
    public void parseResources_FromResourceReadValueException_withNegativeUnitValue_test() {
        final PhysicalSetConfigParser.FromResourceReadValueException exception = assertThrows(
                PhysicalSetConfigParser.FromResourceReadValueException.class, () -> {
                    try {
                        this.parser.parseResources(
                                "/com/example/cashregister/core/physical/test_physical_sets/negative_unit_value/**/*.json");
                    }
                    catch (final CompoundExceptionBase compoundException) {
                        MatcherAssert.assertThat(
                                compoundException,
                                compoundExceptionOnlyOneException(
                                        PhysicalSetConfigParser.FromResourceReadValueException.class));
                        throw (PhysicalSetConfigParser.FromResourceReadValueException)
                                compoundException.getExceptionList().iterator().next();
                    }
                });
        final int causeIndex =
                ExceptionUtils.indexOfThrowable(exception, UnitValue.ValueOfBigIntegerNegativeException.class);
        MatcherAssert.assertThat(causeIndex, greaterThan(0));
    }

    /**
     * A set with a zero unit value fails with
     * {@link PhysicalSetConfigParserResult.AllUnitValuesMustBePositiveException}, as the only exception of the compound
     * exception thrown.
     */
    @Test
    public void parseResources_AllUnitValuesMustBePositiveException_withZeroUnitValue_test() {
        assertThrows(PhysicalSetConfigParserResult.AllUnitValuesMustBePositiveException.class, () -> {
            try {
                this.parser.parseResources("/com/example/cashregister/core/physical/test_physical_sets/zero_unit_value/**/*.json");
            }
            catch (final CompoundExceptionBase compoundException) {
                MatcherAssert.assertThat(compoundException, compoundExceptionOnlyOneException(PhysicalSetConfigParserResult.AllUnitValuesMustBePositiveException.class));
                throw (PhysicalSetConfigParserResult.AllUnitValuesMustBePositiveException) compoundException.getExceptionList().iterator().next();
            }
        });
    }

    /**
     * Every piece must be a multiple of the smallest, so the made-up set {5, 2} (a test fixture, not a real currency)
     * is rejected: 5 is not a multiple of 2. Why the rule: 6 can be made as 2 + 2 + 2, but taking the 5 first leaves 1,
     * which no piece can make.
     */
    @Test
    public void parseResources_AllUnitValuesMustBeMultiplesOfSmallestException_test() {
        assertThrows(PhysicalSetConfigParserResult.AllUnitValuesMustBeMultiplesOfSmallestException.class, () -> {
            try {
                this.parser.parseResources(
                        "/com/example/cashregister/core/physical/test_physical_sets/not_multiple_of_smallest/**/*.json");
            }
            catch (final CompoundExceptionBase compoundException) {
                MatcherAssert.assertThat(
                        compoundException,
                        compoundExceptionOnlyOneException(
                                PhysicalSetConfigParserResult.AllUnitValuesMustBeMultiplesOfSmallestException.class));
                throw (PhysicalSetConfigParserResult.AllUnitValuesMustBeMultiplesOfSmallestException)
                        compoundException.getExceptionList().iterator().next();
            }
        });
    }
}
