package com.example.cashregister.app.rest;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the project's exceptions from {@link ChangeController} into HTTP answers with an RFC 9457 "problem details"
 * body ({@link ProblemDetail}, served as {@code application/problem+json}).
 * <p>
 * The concept: the exception's type already says whose fault a failure is, invalid input (400) or a failure of the
 * application (500); {@link InvalidInputExceptionBase} explains the rule. Spring picks the most specific handler, so
 * an {@code InvalidInputExceptionBase}, which is also a {@link CashRegisterExceptionBase}, gets 400.
 * <p>
 * What the client sees: a 400 detail is the messages of the exception and its causes, so it says what was wrong, e.g.
 * {@code unknown change calculator: BOGUS; available: [FEWEST, MOST, RANDOM, TANGO]}. Such a message may name a limit's
 * property, e.g. the byte limit's; that tells the client which limit it went over, and the property's name says nothing
 * about the server it can use. A row that cannot be used, e.g. an owed value that does not parse, is not a 400: the
 * response is 200, and that row's {@code errors} say why. A 500 detail is a fixed text, and the exception goes to the
 * server log: its messages may name files on the server or the server's own state, which a client has no use for.
 * <p>
 * What is not handled here: Spring MVC's own errors, e.g. 415 for a body not sent as {@code application/json}, are
 * answered by Spring Boot, also as problem details ({@code spring.mvc.problemdetails.enabled} in
 * {@code application.properties}); and an exception that is not the project's, e.g. a {@link NullPointerException} from
 * a bug, gets Spring Boot's default 500 answer, which shows no message.
 * <p>
 * One exception to that, by Spring's rule: Spring also matches an exception's causes, at any depth, so an exception
 * that is not the project's but wraps one of the project's, e.g. an {@link InvalidInputExceptionBase}, would be handled
 * here by that cause; the handler would then get the cause, not the wrapper, and the 500 handler would log the cause.
 * In practice the handler sees the project's exceptions: the project's parsers and writers wrap Jackson's exceptions
 * in their own, e.g. {@code JsonInputParser.ParseInputStreamIOException}, rather than the other way round.
 */
@RestControllerAdvice(assignableTypes = ChangeController.class)
class ChangeExceptionHandler {
    /**
     * The detail of a 500 answer; fixed, see the class comment.
     */
    static final String FAILURE_DETAIL = "the change could not be calculated because of a failure in the "
            + "application; the server log has the details";
    /**
     * Logs the failures answered with 500.
     */
    private static final Logger LOGGER = LoggerFactory.getLogger(ChangeExceptionHandler.class);
    /**
     * Separates the messages of an exception and its causes in a 400 detail.
     */
    private static final String MESSAGE_SEPARATOR = ": ";

    /**
     * Creates the one instance; Spring calls it. Package-private so {@code ChangeExceptionHandlerTests} can also create
     * one, to test {@link #handleInvalidInput} directly.
     */
    ChangeExceptionHandler() {
    }

    /**
     * Answers invalid input with 400 Bad Request; see the class comment and {@link #messagesOf(Throwable)}.
     *
     * @param exception The invalid input, e.g. {@code ChangeCalculatorRegistry.GetUnknownNameException}.
     *
     * @return The problem details: status 400, title "Bad Request", and the messages as the detail.
     */
    @ExceptionHandler(InvalidInputExceptionBase.class)
    ProblemDetail handleInvalidInput(final InvalidInputExceptionBase exception) {
        final String detail = messagesOf(exception);
        final ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        return problemDetail;
    }

    /**
     * Answers a failure of the application with 500 Internal Server Error, and logs it; see the class comment.
     *
     * @param exception The failure, e.g. a results writer that could not write.
     *
     * @return The problem details: status 500, title "Internal Server Error", and {@link #FAILURE_DETAIL}.
     */
    @ExceptionHandler(CashRegisterExceptionBase.class)
    ProblemDetail handleFailure(final CashRegisterExceptionBase exception) {
        LOGGER.error("change calculation failed", exception);
        final ProblemDetail problemDetail =
                ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, FAILURE_DETAIL);
        return problemDetail;
    }

    /**
     * Joins the messages of {@code exception} and its causes, outermost first, leaving out those without a message and
     * those an earlier message already contains.
     * <p>
     * Why the causes too: the project's wrapper exceptions say what failed, and their causes say why. Example: 10,001
     * rows give {@code the input model is not valid: the input has 10001 owed and tendered pairs; the most allowed is
     * 10000; ...}, where the first message alone would not say what was wrong.
     * <p>
     * Why leave out contained messages: some exceptions repeat their cause's message in their own. Example: a body over
     * the byte limit fails inside Jackson, whose exception message includes the limit's message, followed by that same
     * message again as its cause.
     * <p>
     * {@link ExceptionUtils#getThrowableList(Throwable)} stops at a cause that repeats, so a cause cycle cannot loop
     * forever.
     *
     * @param exception The exception.
     *
     * @return The messages, separated by {@code ": "}.
     */
    static String messagesOf(final Throwable exception) {
        final List<Throwable> throwableList = ExceptionUtils.getThrowableList(exception);
        final List<String> messageList = new ArrayList<>();
        for (final Throwable throwable : throwableList) {
            final String message = throwable.getMessage();
            if (message == null) {
                continue;
            }
            final boolean isAlreadyContained = messageList
                    .stream()
                    .anyMatch((final String earlierMessage) -> {
                        return earlierMessage.contains(message);
                    })
                    ;
            if (! isAlreadyContained) {
                messageList.add(message);
            }
        }
        final String messages = String.join(MESSAGE_SEPARATOR, messageList);
        return messages;
    }
}
