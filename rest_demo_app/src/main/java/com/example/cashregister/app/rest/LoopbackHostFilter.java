package com.example.cashregister.app.rest;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/**
 * Answers 403 Forbidden to a request whose {@code Host} header names anything but this machine's loopback address,
 * {@code 127.0.0.1}, {@code [::1]} or {@code localhost}. It sorts before, or with, every other filter of the
 * application: some of Spring Boot's filters, e.g. the character encoding filter, share its highest precedence, and
 * run before or after it in no set order, but they do not read the body.
 * <p>
 * Why: the server listens on {@code 127.0.0.1} only, which keeps other machines out, but not a web page open in a
 * browser on this machine. With DNS rebinding, a page on e.g. {@code http://attacker.example} has its name answered
 * first with the attacker's address and then with {@code 127.0.0.1}; the browser still thinks it talks to
 * {@code attacker.example}, so the page counts as same-origin and may send requests to this API and read the answers,
 * e.g. a RANDOM calculation of the largest input, over and over. Such a request still says
 * {@code Host: attacker.example}, since the browser sends the name it looked up, so checking the {@code Host} header
 * stops it; a request typed or scripted on this machine, e.g. with curl, says {@code 127.0.0.1} or
 * {@code localhost}.
 * <p>
 * Example: {@code curl -H 'Host: attacker.example' http://127.0.0.1:8080/api/change} gets 403, with an RFC 9457
 * problem details body, as the application's own 400 and 500 answers have.
 * <p>
 * Why the highest precedence ({@link Ordered#HIGHEST_PRECEDENCE}): a filter that runs earlier may already have read the
 * request, e.g. Spring's form filter reads a whole form body into memory, with no limit, so the 403 would come only
 * after that. (That filter is also turned off, in {@code application.properties}, as the API reads no forms.)
 * <p>
 * Edge cases:
 * <ul>
 *   <li>The host is taken from {@link HttpServletRequest#getServerName()}, which forwarded headers such as
 *   {@code X-Forwarded-Host} could replace if forwarded-header handling were on; {@code application.properties}
 *   keeps it off ({@code server.forward-headers-strategy=none}), since a rebinding page can send such headers.</li>
 *   <li>A request with no {@code Host} header, which only HTTP/1.0 allows and no browser sends, gets the server's
 *   default host name, {@code localhost}, from Tomcat, so it passes.</li>
 * </ul>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class LoopbackHostFilter extends OncePerRequestFilter {
    /**
     * The host names a request may name, in lower case: the loopback addresses, IPv4 and IPv6 (as a {@code Host}
     * header writes it, in brackets), and the name of them. Fixed, rather than taken from {@code server.address}:
     * whichever of {@code 127.0.0.1} and {@code ::1} the server listens on, a request for this machine names one of
     * these. Another loopback address, e.g. {@code --server.address=127.0.0.2}, is not covered: a request to
     * {@code http://127.0.0.2:8080} names {@code 127.0.0.2} and gets 403.
     */
    static final Set<String> ALLOWED_HOSTS = Set.of("127.0.0.1", "[::1]", "localhost");
    /**
     * The detail of a 403 answer.
     */
    static final String FORBIDDEN_DETAIL = "this server answers only requests for 127.0.0.1, [::1] or localhost";
    /**
     * The body of a 403 answer: problem details, as Spring writes its own; the detail has no JSON-special characters,
     * so it is put in as is.
     */
    static final String FORBIDDEN_BODY = "{\"detail\":\"" + FORBIDDEN_DETAIL + "\",\"status\":403,"
            + "\"title\":\"Forbidden\"}";

    /**
     * Creates the one instance; only Spring calls it. Spring then adds the filter to every request that reaches the
     * application, as for any {@code Filter} bean; not TRACE, which the embedded Tomcat server rejects first (see
     * {@link ChangeController}).
     */
    LoopbackHostFilter() {
    }

    /**
     * Passes the request on when its host is allowed, and answers 403 otherwise.
     * <p>
     * {@link HttpServletRequest#getServerName()} is the host part of the {@code Host} header, without the port, e.g.
     * {@code 127.0.0.1} for {@code Host: 127.0.0.1:8080}; host names are compared ignoring case.
     *
     * @param request The request.
     * @param response The response.
     * @param filterChain The rest of the chain, run only for an allowed host.
     *
     * @throws ServletException When the rest of the chain fails.
     * @throws IOException When writing the answer or the rest of the chain fails.
     */
    @Override
    protected void doFilterInternal(
            final HttpServletRequest request,
            final HttpServletResponse response,
            final FilterChain filterChain) throws ServletException, IOException {
        final String serverName = request.getServerName();
        final String host = serverName.toLowerCase(Locale.ROOT);
        if (ALLOWED_HOSTS.contains(host)) {
            filterChain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        final PrintWriter writer = response.getWriter();
        writer.write(FORBIDDEN_BODY);
    }
}
