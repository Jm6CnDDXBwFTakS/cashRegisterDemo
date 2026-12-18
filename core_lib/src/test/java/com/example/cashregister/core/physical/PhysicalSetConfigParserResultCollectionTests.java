package com.example.cashregister.core.physical;

import com.example.cashregister.core.TestConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link PhysicalSetConfigParserResultCollection}: its validation, and turning it into physical sets.
 */
@SpringBootTest(classes = TestConfig.class)
public class PhysicalSetConfigParserResultCollectionTests {
    @Autowired
    private PhysicalSetConfigParser parser;

    /**
     * Validation runs once per collection: the parser has already validated the collection it returns, so validating
     * it again does nothing.
     */
    @Test
    public void validateOnce_alreadyValidated_doesNothing_test() {
        final PhysicalSetConfigParserResultCollection collection =
                this.parser.parseResources("/com/example/cashregister/core/physical/physical_sets/**/*.json");
        assertDoesNotThrow(collection::validateOnce);
    }

    /**
     * A collection that fails validation is not marked as validated: a second call fails again, rather than passing
     * it. The collection holds one result whose config is {@code null}, so it is not a successful parse.
     */
    @Test
    public void validateOnce_failed_failsAgain_test() {
        final PhysicalSetConfigParserResult failed = PhysicalSetConfigParserResult.fromPhysicalSetConfig(null, null);
        final PhysicalSetConfigParserResultCollection collection =
                new PhysicalSetConfigParserResultCollection(List.of(failed));

        assertThrows(
                PhysicalSetConfigParserResultCollection.ValidateOnceCompoundException.class,
                collection::validateOnce);
        assertThrows(
                PhysicalSetConfigParserResultCollection.ValidateOnceCompoundException.class,
                collection::validateOnce);
    }

    /**
     * A physical set that did not load has no configuration to turn into pieces, so {@code toPhysicalSets} fails with
     * the parser result's {@link PhysicalSetConfigParserResult.QueryPhysicalSetConfigNotPresentException}, not
     * wrapped, rather than with the result's load exception: e.g. a file whose JSON could not be parsed.
     */
    @Test
    public void toPhysicalSets_notLoaded_QueryPhysicalSetConfigNotPresentException_test() {
        final PhysicalSetConfigParserResult notLoaded =
                PhysicalSetConfigParserResult.fromLoadException(new IllegalStateException("not json"));
        final PhysicalSetConfigParserResultCollection collection =
                new PhysicalSetConfigParserResultCollection(List.of(notLoaded));

        assertThrows(
                PhysicalSetConfigParserResult.QueryPhysicalSetConfigNotPresentException.class,
                collection::toPhysicalSets);
    }
}
