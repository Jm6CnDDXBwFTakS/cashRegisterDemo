package com.example.cashregister.app.rest;

import com.example.cashregister.core.shared.io.NativeEncoding;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Spring Boot application entry point of the REST demo application.
 * <p>
 * It runs an embedded web server (Tomcat) that listens on {@code 127.0.0.1:8080} only, see
 * {@code application.properties}: the API has no authentication, so it must not be reachable from other machines.
 * <p>
 * Endpoints, e.g. with the default port:
 * <ul>
 *   <li>{@code POST http://127.0.0.1:8080/api/change}: calculates change, see
 *   {@link com.example.cashregister.app.rest.ChangeController}.</li>
 *   <li>{@code http://127.0.0.1:8080/swagger-ui.html}: the Swagger UI page, which documents the API and can send
 *   requests to it from the browser.</li>
 *   <li>{@code http://127.0.0.1:8080/v3/api-docs}: the OpenAPI description of the API, as JSON, from which the Swagger
 *   UI page is built.</li>
 * </ul>
 * The {@link OpenAPIDefinition} annotation supplies the title and description shown at the top of those pages.
 */
@OpenAPIDefinition(
        info = @Info(
                title = "Cash register change API",
                version = "1",
                description = "Calculates the change, in physical pieces (coins and notes), for owed and tendered "
                        + "amounts. The request body uses the same JSON format as the JSON input files, and the "
                        + "response the same JSON format as the JSON output files; see the README."))
@SpringBootApplication(
        /* the one project root: the core and Tango libraries and this application. scanBasePackages, not a separate
            @ComponentScan: that would replace the scan @SpringBootApplication declares, and with it its exclude
            filters, which keep e.g. test-only @TestComponent classes out */
        scanBasePackages = "com.example.cashregister")
public class RestApplication {
    /**
     * Creates the one instance; only Spring calls it. Use {@link #main(String...)} to start the application.
     */
    RestApplication() {
    }

    /**
     * Starts the REST demo application: builds the Spring application context, with its web server, and returns; the
     * web server keeps the application running until it is stopped, e.g. with Control-C.
     * <p>
     * It first checks that the operating system's text encoding is UTF-8, before anything is read or written; if it
     * is not, it prints why and exits with status 1 (see {@link NativeEncoding#requireUtf8OrExit()}).
     *
     * @param args The command-line arguments, passed on to Spring Boot; e.g. {@code --server.port=9090} makes it
     * listen on port 9090.
     */
    public static void main(final String... args) {
        NativeEncoding.requireUtf8OrExit();
        SpringApplication.run(RestApplication.class, args);
    }
}
