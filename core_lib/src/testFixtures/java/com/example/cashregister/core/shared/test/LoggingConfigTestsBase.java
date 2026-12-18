package com.example.cashregister.core.shared.test;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Checks an application's {@code logback-spring.xml}: that it is on the class path and is well-formed XML. An
 * application's {@code LoggingConfigTests} extends this class and adds nothing.
 * <p>
 * Why a test of its own: the tests never load that file, because logback reads {@code logback-test.xml} (from the test
 * fixtures) first, so a broken file, e.g. one with {@code --} inside a comment, which XML forbids, would pass every
 * other test and only fail when the application starts.
 */
public abstract class LoggingConfigTestsBase {
    /**
     * The application's logging configuration, read by Spring Boot when no {@code logback-test.xml} is present.
     */
    private static final String RESOURCE_NAME = "/logback-spring.xml";

    /**
     * Creates the base part of a subclass; only subclasses call it.
     */
    protected LoggingConfigTestsBase() {
    }

    /**
     * The file parses as XML, and its root element is logback's {@code configuration}.
     *
     * @throws Exception When the file cannot be read or does not parse; the test then fails.
     */
    @Test
    public void logbackSpringXml_wellFormed_test() throws Exception {
        try (final InputStream inputStream = this.getClass().getResourceAsStream(RESOURCE_NAME)) {
            assertNotNull(inputStream, RESOURCE_NAME + " is not on the class path");
            final Document document = DocumentBuilderFactory.newInstance()
                    .newDocumentBuilder()
                    .parse(inputStream)
                    ;
            assertEquals("configuration", document.getDocumentElement().getTagName());
        }
    }
}
