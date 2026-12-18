package com.example.cashregister.app.desktop;

import com.example.cashregister.core.shared.io.NativeEncoding;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * Spring Boot application entry point of the desktop demo: a Swing application, without a web server, that
 * calculates change for a Tango or JSON input file and shows the input and output files (and, for Tango input, the
 * error details file) in a window.
 * {@link DesktopRunner} starts the work once the context is up.
 */
@SpringBootApplication(
        /* the one project root: the core and Tango libraries and this application. scanBasePackages, not a separate
            @ComponentScan: that would replace the scan @SpringBootApplication declares, and with it its exclude
            filters, which keep e.g. test-only @TestComponent classes out */
        scanBasePackages = "com.example.cashregister")
public class DesktopApplication {
    /**
     * Creates the one instance; only Spring calls it. Use {@link #main(String...)} to start the application.
     */
    DesktopApplication() {
    }

    /**
     * Starts the desktop demo application: builds the Spring application context, without a web server, and runs it.
     * <p>
     * It first checks that the operating system's text encoding is UTF-8, and if it is not, prints why and exits with
     * status 1 (see {@link NativeEncoding#requireUtf8OrExit()}). Then it sets
     * {@code java.awt.headless} to {@code false}, because Spring Boot otherwise makes the JVM headless and the demo's
     * Swing windows could not open.
     *
     * @param args The command-line arguments, passed on to Spring Boot; e.g. {@code --key=value} sets a Spring
     * property.
     */
    public static void main(final String... args) {
        NativeEncoding.requireUtf8OrExit();
        System.setProperty("java.awt.headless", "false");
        new SpringApplicationBuilder(DesktopApplication.class)
                .web(WebApplicationType.NONE)
                .run(args)
                ;
    }
}
