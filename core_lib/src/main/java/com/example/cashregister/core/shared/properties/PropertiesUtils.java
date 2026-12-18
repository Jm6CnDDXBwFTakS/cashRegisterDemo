package com.example.cashregister.core.shared.properties;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.io.Closing;
import com.example.cashregister.core.shared.io.StrictUtf8Reader;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.Properties;

/**
 * Reads a properties file from the class path, with JVM System property overrides, e.g.
 * {@code -Dcashregister.currency=EUR} replaces that property's value in
 * {@code /cash_register.properties}.
 * <p>
 * A Spring component, injected into the properties beans, so a test could replace the one instance with a mock;
 * final, as nothing subclasses it.
 */
@Component(PropertiesUtils.QUALIFIER)
public final class PropertiesUtils {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.shared.properties.PropertiesUtils";

    /**
     * Creates the one instance; only Spring calls it.
     */
    private PropertiesUtils() {
    }

    /**
     * Reads a properties resource, then replaces each value that a JVM System property of the same name overrides.
     * <p>
     * Only the properties in the resource can be overridden: a System property of any other name, e.g. a misspelled
     * one, is not added, so the result holds the resource's names only.
     * <p>
     * Each override is read once, with {@link System#getProperty(String)}, and used only when it is a value: checking
     * first and reading again could see another thread clear the property in between, and then store {@code null},
     * which {@link Properties} rejects with a {@link NullPointerException}. {@code getProperty} also only gives
     * {@code String} values, the only kind {@link Properties#getProperty(String)} can return later.
     *
     * @param propertiesResourceName The properties resource to parse.
     *
     * @return The properties object, which consists of the properties set in the provided resource, each overwritten
     * by a JVM System property of the same name, if there is one.
     */
    public Properties getProperties(final String propertiesResourceName) {
        final Properties properties = this.parsePropertiesFile(propertiesResourceName);
        for (final String name : properties.stringPropertyNames()) {
            final String override = System.getProperty(name);
            if (override != null) {
                properties.setProperty(name, override);
            }
        }
        return properties;
    }

    /**
     * Clears the JVM System properties that override the properties of a resource; tests use it to undo an override.
     *
     * @param propertiesResourceName The properties resource whose property names are cleared.
     */
    public void removeSystemPropertiesOverrides(final String propertiesResourceName) {
        final Properties properties = this.parsePropertiesFile(propertiesResourceName);
        for (final Object key : properties.keySet()) {
            System.getProperties().remove(key);
        }
    }

    /**
     * Reads a properties resource.
     *
     * @param propertiesResourceName The properties resource to parse, e.g. {@code "/cash_register.properties"}.
     *
     * @return The properties parsed from the resource.
     *
     * @throws ParsePropertiesFileNotFoundException When there is no resource with that name; without this check, the
     * load would fail later with a {@link NullPointerException} that does not name the resource.
     */
    private Properties parsePropertiesFile(final String propertiesResourceName) {
        /* built before the stream is opened, so this allocation cannot leave it open; see Closing for the short gap
            that remains */
        final Properties properties = new Properties();
        final InputStream inputStream = this.getClass().getResourceAsStream(propertiesResourceName);
        if (inputStream == null) {
            throw new ParsePropertiesFileNotFoundException(propertiesResourceName);
        }
        this.propertiesLoadWrapper(properties, inputStream);
        return properties;
    }

    /**
     * Loads the stream into the properties, then closes the stream.
     * <p>
     * The file is read as strict UTF-8, as every input file is (see {@link StrictUtf8Reader}), not as ISO 8859-1, which
     * {@link Properties#load(InputStream)} would use; e.g. a {@code €} in a comment is read as one character, and bytes
     * that are not valid UTF-8 fail the load.
     * <p>
     * Why close it here: {@link Properties#load(java.io.Reader)} reads to the end but leaves the stream open, and each
     * call of {@link #getProperties(String)} or {@link #removeSystemPropertiesOverrides(String)} opens a new one, so
     * without this every call would leak a stream.
     *
     * @param properties The properties object to load.
     * @param inputStream The properties file's bytes; closed when this returns or throws.
     *
     * @throws PropertiesLoadException When {@link Properties#load(java.io.Reader)} or closing the stream fails; that
     * exception is the cause.
     */
    void propertiesLoadWrapper(final Properties properties, final InputStream inputStream) {
        /* Closing, not try-with-resources, which can let a self-suppression error replace a failure; see Closing */
        try {
            Closing.runThenClose(
                    () -> {
                        properties.load(new StrictUtf8Reader(inputStream));
                    },
                    inputStream::close);
        }
        catch (final Exception exception) {
            throw new PropertiesLoadException(exception);
        }
    }

    /**
     * Thrown by {@link #parsePropertiesFile(String)} when there is no resource with that name.
     */
    public static final class ParsePropertiesFileNotFoundException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ParsePropertiesFileNotFoundException(final String propertiesResourceName) {
            super(String.format("properties resource not found. propertiesResourceName => %s", propertiesResourceName));
        }
    }

    /**
     * Thrown by {@link #propertiesLoadWrapper(Properties, InputStream)} when the stream cannot be read as properties,
     * or closing it fails.
     */
    public static final class PropertiesLoadException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        PropertiesLoadException(final Throwable cause) {
            super("error during properties load", cause);
        }
    }
}
