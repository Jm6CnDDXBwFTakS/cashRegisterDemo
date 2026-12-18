package com.example.cashregister.core.shared.properties;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.config.CashRegisterProperties;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import java.util.Properties;

import static com.example.cashregister.core.CurrencyConstantsForTests.EUR_CURRENCY;
import static com.example.cashregister.core.CurrencyConstantsForTests.USD_CURRENCY;
import static org.hamcrest.collection.IsMapContaining.hasKey;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNull.notNullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/**
 * Tests of {@link PropertiesUtils}: loading properties files and closing the streams.
 * Runs in the Spring context from {@link TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class PropertiesUtilsTests {
    @Autowired
    private PropertiesUtils propertiesUtils;

    @Autowired
    private CashRegisterProperties cashRegisterProperties;

    /**
     * {@code /cash_register.properties} loads and has the currency key, and the bean's currency follows
     * {@link CashRegisterProperties#setCurrencyCode(String)} (EUR, then USD).
     */
    @Test
    public void getProperties_test() {
        this.cashRegisterProperties.setCurrencyCode("EUR");
        final Properties eurProperties = this.propertiesUtils.getProperties("/cash_register.properties");
        MatcherAssert.assertThat(eurProperties, notNullValue());
        MatcherAssert.assertThat(eurProperties, hasKey(CashRegisterProperties.CURRENCY_PROPERTY_NAME));
        MatcherAssert.assertThat(this.cashRegisterProperties.getCurrency(), equalTo(EUR_CURRENCY));

        this.cashRegisterProperties.setCurrencyCode("USD");
        final Properties usdProperties = this.propertiesUtils.getProperties("/cash_register.properties");
        MatcherAssert.assertThat(usdProperties, notNullValue());
        MatcherAssert.assertThat(usdProperties, hasKey(CashRegisterProperties.CURRENCY_PROPERTY_NAME));
        MatcherAssert.assertThat(this.cashRegisterProperties.getCurrency(), equalTo(USD_CURRENCY));
    }

    /**
     * A failure, here from the null stream, is wrapped in {@link PropertiesUtils.PropertiesLoadException}. The
     * {@link NullPointerException} comes from {@code inputStream::close} on the null stream, before the body that
     * calls {@link Properties#load(InputStream)} runs; see {@link com.example.cashregister.core.shared.io.Closing}.
     */
    @Test
    public void propertiesLoadWrapper_PropertiesLoadException_test() {
        final PropertiesUtils.PropertiesLoadException exception = assertThrows(
                PropertiesUtils.PropertiesLoadException.class, () -> {
                    this.propertiesUtils.propertiesLoadWrapper(null, null);
                });
        /*
         * The NPE comes from the null check of inputStream::close, in propertiesLoadWrapper itself, not from the
         * body. That check is Objects.requireNonNull with javac, and a getClass() call with Eclipse's compiler, so the
         * first frame outside Objects is propertiesLoadWrapper either way. If the body ran first, that frame would be
         * in the body's lambda or in java.io instead.
         */
        final Throwable cause = exception.getCause();
        MatcherAssert.assertThat(cause, instanceOf(NullPointerException.class));
        final String objectsClassName = Objects.class.getName();
        final StackTraceElement[] stackTrace = cause.getStackTrace();
        final StackTraceElement firstFrameOutsideObjects = Arrays
                .stream(stackTrace)
                .filter((final StackTraceElement frame) -> {
                    final String className = frame.getClassName();
                    return ! className.equals(objectsClassName);
                })
                .findFirst()
                .orElseThrow()
                ;
        MatcherAssert.assertThat(firstFrameOutsideObjects.getClassName(), equalTo(PropertiesUtils.class.getName()));
        MatcherAssert.assertThat(firstFrameOutsideObjects.getMethodName(), equalTo("propertiesLoadWrapper"));
    }

    /**
     * The stream is closed after a successful load, so repeated calls do not leak streams.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void propertiesLoadWrapper_closesStream_test() throws IOException {
        final byte[] bytes = "key=value".getBytes(StandardCharsets.ISO_8859_1);
        final InputStream inputStream = spy(new ByteArrayInputStream(bytes));
        final Properties properties = new Properties();
        this.propertiesUtils.propertiesLoadWrapper(properties, inputStream);
        final Object value = properties.get("key");
        MatcherAssert.assertThat(value, equalTo("value"));
        verify(inputStream).close();
    }

    /**
     * The stream is also closed when the load fails.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void propertiesLoadWrapper_closesStreamOnException_test() throws IOException {
        final InputStream inputStream = spy(new ByteArrayInputStream(new byte[0]));
        assertThrows(PropertiesUtils.PropertiesLoadException.class, () -> {
            this.propertiesUtils.propertiesLoadWrapper(null, inputStream);
        });
        verify(inputStream).close();
    }

    /**
     * A properties file that does not exist is reported with
     * {@link PropertiesUtils.ParsePropertiesFileNotFoundException}.
     */
    @Test
    public void getProperties_ParsePropertiesFileNotFoundException_test() {
        assertThrows(PropertiesUtils.ParsePropertiesFileNotFoundException.class, () -> {
            this.propertiesUtils.getProperties("/does_not_exist.properties");
        });
    }

    /**
     * Reloads the settings, undoing the {@code setCurrencyCode} calls, so later tests see the
     * {@code cash_register.properties} defaults; no test here sets a System property, but removing the overrides is
     * what reloads.
     */
    @AfterEach
    public void after() {
        this.cashRegisterProperties.removeSystemPropertiesOverrides();
    }
}
