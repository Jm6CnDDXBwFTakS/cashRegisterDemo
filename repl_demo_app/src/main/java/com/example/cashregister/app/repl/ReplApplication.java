package com.example.cashregister.app.repl;

import com.example.cashregister.core.shared.io.NativeEncoding;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * Spring Boot application entry point of the REPL demo: a console application, without a web server, run by Spring
 * Shell. Its {@code repl} command asks for the currency, locales, owed and tendered values, and calculator in turn,
 * then prints the result; see {@code CompleteRepl}.
 */
@SpringBootApplication(
        /* the one project root: the core and Tango libraries and this application. scanBasePackages, not a separate
            @ComponentScan: that would replace the scan @SpringBootApplication declares, and with it its exclude
            filters, which keep e.g. test-only @TestComponent classes out */
        scanBasePackages = "com.example.cashregister")
public class ReplApplication {
    /**
     * Creates the one instance; only Spring calls it. Use {@link #main(String...)} to start the application.
     */
    ReplApplication() {
    }

    /**
     * Starts the REPL demo application: builds the Spring application context, without a web server, and runs it.
     * <p>
     * It first checks that the operating system's text encoding is UTF-8, before anything is read or written; if it
     * is not, it prints why and exits with status 1 (see {@link NativeEncoding#requireUtf8OrExit()}).
     *
     * @param args The command-line arguments, passed on to Spring Boot; e.g. {@code --key=value} sets a Spring
     * property.
     */
    public static void main(final String... args) {
        NativeEncoding.requireUtf8OrExit();
        new SpringApplicationBuilder(ReplApplication.class)
                .web(WebApplicationType.NONE)
                .run(args)
                ;
    }
}
