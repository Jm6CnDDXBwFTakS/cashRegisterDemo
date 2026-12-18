package com.example.cashregister.app.rest;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.SequenceInputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.hamcrest.core.AnyOf.anyOf;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Sends requests through a real embedded web server, on a free port, with the JDK's {@link HttpClient}: this checks
 * what MockMvc cannot, e.g. that the server starts with the application's settings, that the response body is UTF-8
 * on the wire, how the server reads a streamed body, and which address it listens on.
 * <p>
 * Each test has two minutes in all, on a thread of its own ({@link Timeout.ThreadMode#SEPARATE_THREAD}), so it fails
 * rather than hangs the build however it gets stuck: a request's own timeout covers only the wait for the answer's
 * headers, not reading its body, and closing the {@link HttpClient} waits for any request still running.
 */
@SpringBootTest(classes = RestApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Timeout(value = 2, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
public class RestApplicationServerTests {
    /**
     * The IPv4 loopback address, the one the server listens on ({@code server.address}). It is named explicitly
     * because {@link InetAddress#getLoopbackAddress()} returns the IPv6 one, {@code ::1}, when the JVM prefers IPv6
     * addresses ({@code -Djava.net.preferIPv6Addresses=true}).
     */
    private static final InetAddress LOOPBACK_ADDRESS = InetAddress.ofLiteral("127.0.0.1");
    /**
     * Matches the echoed {@code outputLocale} property in a JSON answer, e.g. {@code "outputLocale" : "fr-FR"}; see
     * {@link #withoutLocaleTag(String)}.
     */
    private static final Pattern LOCALE_TAG_PROPERTY_PATTERN = Pattern.compile("\"outputLocale\" : \"[^\"]*\"");
    /**
     * Matches a row's {@code id} property in a JSON answer, e.g. {@code "id" : "1812c86e-dcc8-4ade-89c7-a56db2f2e18b"};
     * see {@link #withoutIds(String)}.
     */
    private static final Pattern ID_PROPERTY_PATTERN = Pattern.compile("\"id\" : \"[0-9a-f-]+\"");
    /**
     * How many bytes {@link #apiDocsStatus(String...)} reads: the start of an HTTP/1.1 status line, up to and
     * including the status code, e.g. {@code HTTP/1.1 403}.
     */
    private static final int STATUS_LINE_START_LENGTH = "HTTP/1.1 403".length();
    /**
     * Matches the start of a status line, e.g. {@code HTTP/1.1 403}, with the status code as group 1.
     */
    private static final Pattern STATUS_LINE_START_PATTERN = Pattern.compile("HTTP/1\\.1 (\\d{3})");
    /**
     * How long a request may take, from connecting to the end of the answer's headers; far more than the server
     * needs, so only a stalled server fails, and fails the test rather than hanging the build.
     */
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    /**
     * How long a plain socket may take to connect, in milliseconds, as
     * {@link Socket#connect(java.net.SocketAddress, int)} takes it. A connection on this machine takes far less; to an
     * address that drops connections, this is how long a test waits before the connection counts as failed.
     */
    private static final int SOCKET_CONNECT_TIMEOUT_MILLIS = 5_000;
    /**
     * How long a plain socket may wait for the answer, in milliseconds, as {@link Socket#setSoTimeout(int)} takes it;
     * far more than the server needs, so only a stalled server fails, and fails the test rather than hanging it.
     */
    private static final int SOCKET_READ_TIMEOUT_MILLIS = 10_000;
    /**
     * A EUR request body with one row, written in fr-FR.
     */
    private static final String EUR_REQUEST_BODY = "{\"currency\":\"EUR\",\"inputLocale\":\"fr-FR\","
            + "\"owedAndTenderedList\":[{\"owed\":\"3,00\",\"tendered\":\"5,50\"}]}";

    /**
     * The free port the server was started on, for this test class.
     */
    @LocalServerPort
    private int port;

    /**
     * A EUR request, answered in fr-FR, comes back as 200 with the euro sign, which is not ASCII, encoded as UTF-8.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     * @throws InterruptedException Not expected; the test fails if it is thrown.
     */
    @Test
    public void changeEndpoint_realServer_utf8Answer_test() throws IOException, InterruptedException {
        final HttpRequest request = this.changeRequest(
                "?outputLocale=fr-FR",
                HttpRequest.BodyPublishers.ofString(EUR_REQUEST_BODY, StandardCharsets.UTF_8));

        try (final HttpClient client = newClient()) {
            final HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            MatcherAssert.assertThat(response.statusCode(), equalTo(200));
            MatcherAssert.assertThat(response.body(), containsString("€ (EUR)"));
        }
    }

    /**
     * Requests sent at the same time, each with its own output locale, are each answered in their own locale: the
     * locale is built per request, not stored in a shared bean, so requests do not see each other's.
     * <p>
     * How: first one request per locale is sent alone, and its answer kept as that locale's reference; then
     * {@code requestsPerTag} requests per locale are sent at the same time, and each answer must equal its locale's
     * reference exactly, the formatted amounts included, not only the echoed locale tag. The four locales write amounts
     * four different ways, which the test checks too, so a mixed-up answer differs in its amounts, not only in its tag.
     * The default calculator, FEWEST, is used because its answer is the same every time; RANDOM's is not. Each row's
     * {@code id} is new in every answer, so it is blanked before comparing; see {@link #withoutIds(String)}.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void changeEndpoint_concurrentRequests_ownOutputLocale_test() throws Exception {
        /* four locales that write the change, 2.50 euros, four different ways: 2,50 €, EUR 2.50, €2.50, and with
            Arabic-Indic digits and an Arabic decimal separator, ٢٫٥٠ € */
        final List<String> languageTags = List.of("fr-FR", "de-CH", "en-US", "ar-EG");
        final int requestsPerTag = 4;

        try (final HttpClient client = newClient()) {
            final Map<String, String> referenceBodies = this.referenceBodiesByTag(client, languageTags);
            final long distinctAnswerCount = referenceBodies
                    .values()
                    .stream()
                    .map((final String body) -> {
                        return withoutLocaleTag(body);
                    })
                    .distinct()
                    .count()
                    ;
            MatcherAssert.assertThat(
                    "each locale writes the amounts its own way",
                    distinctAnswerCount,
                    equalTo((long) languageTags.size()));

            final List<SentRequest> sentRequests = this.sendAllAtOnce(client, languageTags, requestsPerTag);
            for (final SentRequest sentRequest : sentRequests) {
                final CompletableFuture<HttpResponse<String>> future = sentRequest.future();
                final HttpResponse<String> response = future.get(REQUEST_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
                final String referenceBody = referenceBodies.get(sentRequest.languageTag());
                MatcherAssert.assertThat(response.statusCode(), equalTo(200));
                MatcherAssert.assertThat(withoutIds(response.body()), equalTo(referenceBody));
            }
        }
    }

    /**
     * A streamed (chunked) body larger than {@code cashregister.max-input-bytes} (1 MiB by default) is answered with
     * 400 by the real server: the parser stops reading at the limit, so the rest of the body is never parsed. The body
     * is about 2 MB, a bounded stream built in memory, not an endless one.
     * <p>
     * Why 2 MB and not more: after answering, Tomcat reads and discards the rest of the body only up to 2 MiB more
     * ({@code server.tomcat.max-swallow-size}), then closes the connection. Up to 1 MiB read plus 2 MiB discarded,
     * {@link HttpClient} always gets the whole 400. Somewhat past that, it still got the 400 in one test, up to about
     * 5 MB, probably because it reads the answer while it is still sending, and so had the whole answer before the
     * connection closed. At about 6 MB or more (it depends on the machine), {@code send} often threw an
     * {@link IOException} instead, so the 400 never reached the caller, most likely because the client was still
     * sending when the connection closed. 2 MB keeps the test well inside the range where the answer always arrives.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     * @throws InterruptedException Not expected; the test fails if it is thrown.
     */
    @Test
    public void changeEndpoint_streamedBodyOverLimit_badRequest_test() throws IOException, InterruptedException {
        final String head = "{\"currency\":\"USD\",\"inputLocale\":\"en-US\",\"owedAndTenderedList\":[";
        final String rows = String.join(",", Collections.nCopies(60_000, "{\"owed\":\"1.00\",\"tendered\":\"2.00\"}"));
        final String tail = "]}";
        final InputStream headStream = new ByteArrayInputStream(head.getBytes(StandardCharsets.UTF_8));
        final InputStream rowsStream = new ByteArrayInputStream(rows.getBytes(StandardCharsets.UTF_8));
        final InputStream tailStream = new ByteArrayInputStream(tail.getBytes(StandardCharsets.UTF_8));
        final InputStream rowsAndTail = new SequenceInputStream(rowsStream, tailStream);
        final InputStream body = new SequenceInputStream(headStream, rowsAndTail);
        /* ofInputStream has no length, so the client sends the body chunked, as a stream */
        final HttpRequest.BodyPublisher bodyPublisher = HttpRequest.BodyPublishers.ofInputStream(() -> {
            return body;
        });
        final HttpRequest request = this.changeRequest("", bodyPublisher);

        try (final HttpClient client = newClient()) {
            final HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            MatcherAssert.assertThat(response.statusCode(), equalTo(400));
            MatcherAssert.assertThat(response.body(), containsString("larger than the limit of 1048576 bytes"));
        }
    }

    /**
     * {@code [::1]}, the IPv6 loopback address, is allowed as a {@code Host}, as the real server reads it: Tomcat
     * keeps the brackets of an IPv6 host, e.g. {@code Host: [::1]:8080} gives the server name {@code [::1]}, which is
     * how {@code LoopbackHostFilter.ALLOWED_HOSTS} writes it. MockMvc tests cannot show this, as they build the
     * request without Tomcat.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void hostIpv6Loopback_allowed_test() throws IOException {
        final int status = this.apiDocsStatus("Host: [::1]:" + this.port);
        MatcherAssert.assertThat(status, equalTo(200));
    }

    /**
     * Forwarded headers do not change the host the filter checks ({@code server.forward-headers-strategy=none} in
     * {@code application.properties}): a request for {@code attacker.example} that claims, with
     * {@code X-Forwarded-Host}, to be for {@code 127.0.0.1}, as a rebinding page could, still gets 403.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void forwardedHost_ignored_test() throws IOException {
        final int status = this.apiDocsStatus(
                "Host: attacker.example",
                "X-Forwarded-Host: 127.0.0.1",
                "X-Forwarded-Proto: http",
                "X-Forwarded-For: 127.0.0.1");
        MatcherAssert.assertThat(status, equalTo(403));
    }

    /**
     * The server listens on {@code 127.0.0.1} only ({@code server.address} in {@code application.properties}): a
     * connection to the same port on another address of this machine, e.g. its LAN address, fails (refused, rejected
     * or dropped). Skipped when the machine has no IPv4 address other than loopback.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void server_listensOnLoopbackOnly_test() throws IOException {
        final Optional<InetAddress> otherAddress = findNonLoopbackIpv4Address();
        Assumptions.assumeTrue(otherAddress.isPresent(), "this machine has no IPv4 address other than loopback");

        final InetSocketAddress loopbackEndpoint = new InetSocketAddress(LOOPBACK_ADDRESS, this.port);
        try (final Socket loopbackSocket = new Socket()) {
            loopbackSocket.connect(loopbackEndpoint, SOCKET_CONNECT_TIMEOUT_MILLIS);
        }
        final InetSocketAddress otherEndpoint = new InetSocketAddress(otherAddress.get(), this.port);
        final IOException failure = assertThrows(IOException.class, () -> {
            try (final Socket otherSocket = new Socket()) {
                otherSocket.connect(otherEndpoint, SOCKET_CONNECT_TIMEOUT_MILLIS);
            }
        });
        /* refused (ConnectException), rejected by a firewall (e.g. NoRouteToHostException, another
            SocketException), or dropped by one (timed out): either way nothing answered */
        MatcherAssert.assertThat(
                failure,
                anyOf(instanceOf(SocketException.class), instanceOf(SocketTimeoutException.class)));
    }

    /**
     * Sends a GET of the API documentation over a plain socket, with the given header lines, and returns the status
     * code of the answer.
     * <p>
     * Why a plain socket: {@link HttpClient} does not let a request set its own {@code Host} header, a restricted
     * header, and these tests are about that header. Only the start of the status line is read, e.g.
     * {@code HTTP/1.1 403} (see {@link #STATUS_LINE_START_LENGTH}), so the answer's size does not matter.
     *
     * @param headerLines The header lines, e.g. {@code Host: [::1]:8080}, without line ends.
     *
     * @return The status code, e.g. 403.
     *
     * @throws IOException When the connection fails.
     * @throws StatusLineException When the answer does not start with an HTTP/1.1 status line, e.g. it ends early.
     */
    private int apiDocsStatus(final String... headerLines) throws IOException {
        final String headers = String.join("\r\n", headerLines);
        final String request = "GET /v3/api-docs HTTP/1.1\r\n" + headers + "\r\nConnection: close\r\n\r\n";
        final byte[] requestBytes = request.getBytes(StandardCharsets.US_ASCII);
        final InetSocketAddress endpoint = new InetSocketAddress(LOOPBACK_ADDRESS, this.port);
        try (final Socket socket = new Socket()) {
            socket.connect(endpoint, SOCKET_CONNECT_TIMEOUT_MILLIS);
            socket.setSoTimeout(SOCKET_READ_TIMEOUT_MILLIS);
            final OutputStream outputStream = socket.getOutputStream();
            outputStream.write(requestBytes);
            outputStream.flush();
            final InputStream inputStream = socket.getInputStream();
            final byte[] statusLineBytes = inputStream.readNBytes(STATUS_LINE_START_LENGTH);
            final String statusLine = new String(statusLineBytes, StandardCharsets.US_ASCII);
            final Matcher matcher = STATUS_LINE_START_PATTERN.matcher(statusLine);
            if (! matcher.matches()) {
                throw new StatusLineException(statusLine);
            }
            final String statusCode = matcher.group(1);
            return Integer.parseInt(statusCode);
        }
    }

    /**
     * Sends one request per locale, one after the other, and keeps each answer as that locale's reference, the answer
     * a request in that locale must get when it is not sent alone. Each answer must be 200 and echo its own locale
     * tag, so a reference is known to be right before the concurrent requests are compared with it.
     *
     * @param client The client of the test.
     * @param languageTags The output locales, e.g. {@code fr-FR}.
     *
     * @return The reference answer of each locale, by language tag, with blank ids; see {@link #withoutIds(String)}.
     *
     * @throws IOException When a request fails.
     * @throws InterruptedException When the test is interrupted while waiting for an answer.
     */
    private Map<String, String> referenceBodiesByTag(final HttpClient client, final List<String> languageTags)
            throws IOException, InterruptedException {
        final Map<String, String> referenceBodies = new HashMap<>();
        for (final String languageTag : languageTags) {
            final HttpRequest request = this.eurRequestIn(languageTag);
            final HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            MatcherAssert.assertThat(response.statusCode(), equalTo(200));
            MatcherAssert.assertThat(
                    response.body(),
                    containsString("\"outputLocale\" : \"" + languageTag + "\""));
            referenceBodies.put(languageTag, withoutIds(response.body()));
        }
        return referenceBodies;
    }

    /**
     * Sends {@code requestsPerTag} requests per locale without waiting for any answer, so the server handles them at
     * the same time. The locales take turns, e.g. fr-FR, de-CH, en-US, ar-EG, fr-FR, ..., so requests in different
     * locales overlap.
     *
     * @param client The client of the test.
     * @param languageTags The output locales, e.g. {@code fr-FR}.
     * @param requestsPerTag How many requests to send per locale.
     *
     * @return Each request's locale with its pending answer, in the order sent.
     */
    private List<SentRequest> sendAllAtOnce(
            final HttpClient client,
            final List<String> languageTags,
            final int requestsPerTag) {
        final List<SentRequest> sentRequests = new ArrayList<>();
        for (int index = 0; index < requestsPerTag; index++) {
            for (final String languageTag : languageTags) {
                final HttpRequest request = this.eurRequestIn(languageTag);
                final CompletableFuture<HttpResponse<String>> future =
                        client.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                sentRequests.add(new SentRequest(languageTag, future));
            }
        }
        return sentRequests;
    }

    /**
     * Builds a POST request of {@link #EUR_REQUEST_BODY}, to be answered in {@code languageTag}.
     *
     * @param languageTag The output locale, e.g. {@code fr-FR}.
     *
     * @return The request.
     */
    private HttpRequest eurRequestIn(final String languageTag) {
        return this.changeRequest(
                "?outputLocale=" + languageTag,
                HttpRequest.BodyPublishers.ofString(EUR_REQUEST_BODY, StandardCharsets.UTF_8));
    }

    /**
     * Builds a POST request to the change endpoint on this test's server.
     *
     * @param query The query string, e.g. {@code ?outputLocale=fr-FR}, or empty.
     * @param bodyPublisher The JSON body.
     *
     * @return The request.
     */
    private HttpRequest changeRequest(final String query, final HttpRequest.BodyPublisher bodyPublisher) {
        final URI uri = URI.create("http://127.0.0.1:" + this.port + "/api/change" + query);
        return HttpRequest
                .newBuilder(uri)
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(bodyPublisher)
                .build()
                ;
    }

    /**
     * Creates the HTTP client of a test, with a connect timeout, so a server that does not accept the connection
     * fails the test instead of hanging it; see {@link #REQUEST_TIMEOUT}, which each request also has.
     *
     * @return A new client; the caller closes it.
     */
    private static HttpClient newClient() {
        return HttpClient
                .newBuilder()
                .connectTimeout(REQUEST_TIMEOUT)
                .build()
                ;
    }

    /**
     * Finds an IPv4 address of this machine that is not a loopback address, e.g. its LAN address, on an interface
     * that is up: an interface that is down may keep its address, but a connection to it can fail whatever address
     * the server listens on, so the test would pass without checking anything.
     *
     * @return The address, or empty if there is none.
     *
     * @throws SocketException When the network interfaces cannot be listed.
     */
    private static Optional<InetAddress> findNonLoopbackIpv4Address() throws SocketException {
        final Optional<InetAddress> address = NetworkInterface
                .networkInterfaces()
                .filter((final NetworkInterface networkInterface) -> {
                    return isUp(networkInterface);
                })
                .flatMap(NetworkInterface::inetAddresses)
                .filter((final InetAddress candidate) -> {
                    return candidate instanceof Inet4Address && ! candidate.isLoopbackAddress();
                })
                .findFirst()
                ;
        return address;
    }

    /**
     * Blanks every row's {@code id} in a JSON answer, since each answer gets new ones, so that two answers to the
     * same request can be compared. Example: {@code "id" : "1812c86e-dcc8-4ade-89c7-a56db2f2e18b"} becomes
     * {@code "id" : ""}.
     *
     * @param answer The JSON answer, as the server writes it.
     *
     * @return The answer with blank ids.
     */
    private static String withoutIds(final String answer) {
        return ID_PROPERTY_PATTERN.matcher(answer).replaceAll("\"id\" : \"\"");
    }

    /**
     * Removes the echoed {@code outputLocale} from a JSON answer, so that what is left differs between
     * locales only if the amounts are written differently.
     *
     * @param answer The JSON answer, as the server writes it.
     *
     * @return The answer without its locale tag.
     */
    private static String withoutLocaleTag(final String answer) {
        return LOCALE_TAG_PROPERTY_PATTERN.matcher(answer).replaceAll("");
    }

    /**
     * Whether {@code networkInterface} is up, i.e. can carry connections.
     *
     * @param networkInterface The interface.
     *
     * @return {@code true} if it is up; {@code false} if it is down, or its state cannot be read.
     */
    private static boolean isUp(final NetworkInterface networkInterface) {
        try {
            return networkInterface.isUp();
        }
        catch (final SocketException _) {
            return false;
        }
    }

    /**
     * A request sent by {@link #sendAllAtOnce(HttpClient, List, int)}: the locale it asked for, paired with its answer,
     * so each answer is compared with the reference of its own locale.
     *
     * @param languageTag The output locale of the request, e.g. {@code fr-FR}.
     * @param future The answer, once it has arrived.
     */
    private record SentRequest(String languageTag, CompletableFuture<HttpResponse<String>> future) {
    }

    /**
     * Thrown by {@link #apiDocsStatus(String...)} when the answer does not start with an HTTP/1.1 status line, e.g. the
     * server closed the connection before answering. Its message shows the bytes read, so a failing test says what came
     * back; without the check, {@link Matcher#group(int)} would fail with an {@link IllegalStateException} whose
     * message, {@code No match found}, does not show the bytes. It is an {@link IOException}, like the helper's other
     * failures.
     */
    private static final class StatusLineException extends IOException {
        private static final long serialVersionUID = 1L;

        /**
         * Builds the exception.
         *
         * @param statusLine The bytes read, as text, e.g. {@code "HTTP/1"} for an answer that ended early.
         */
        private StatusLineException(final String statusLine) {
            super("not the start of an HTTP/1.1 status line: \"" + statusLine + "\"");
        }
    }
}
