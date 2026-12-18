package com.example.cashregister.app.repl;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * Spring test configuration for the REPL demo app tests: scans the project root, i.e. the core and Tango libraries and
 * this application, except {@link ReplApplication}.
 * <p>
 * Why not ReplApplication: it turns on Spring Boot's auto-configuration, which includes Spring Shell's, so each test
 * context would start a shell; the tests drive the REPL themselves. {@code ReplApplicationTests} runs the real
 * application through {@code main}.
 * <p>
 * The tests are in the scanned package, so a test that replaces a bean, e.g. the REPL's input stream, does so from a
 * plain nested class rather than a {@code @Configuration}, which the scan would add to every test's context; see
 * {@code ReplRunnerTestsBase}.
 */
@SpringBootConfiguration
@ComponentScan(
        basePackages = "com.example.cashregister",
        excludeFilters = @ComponentScan.Filter(type = FilterType.ANNOTATION, classes = SpringBootApplication.class))
public class TestConfig {

}
