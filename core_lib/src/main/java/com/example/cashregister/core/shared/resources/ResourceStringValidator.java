package com.example.cashregister.core.shared.resources;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

/**
 * Rejects resource names and location patterns that cannot name a resource, e.g. a blank string, before Spring is
 * asked for them, so the error names the problem rather than a missing resource.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@Component(ResourceStringValidator.QUALIFIER)
public final class ResourceStringValidator {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.shared.resources.ResourceStringValidator";

    /**
     * The resource string that names the current directory. Rejected because it names a directory, not a resource or
     * a pattern of resources such as {@code "/com/example/cashregister/core/physical/physical_sets/*.json"}.
     */
    private static final String CURRENT_DIRECTORY = ".";

    /**
     * Checks a resource name or location pattern.
     *
     * @param resourceString The resource string to check.
     *
     * @throws ResourceStringIsBlankException When {@code resourceString} is null, empty, or whitespace.
     * @throws ResourceStringIsFullStopException When {@code resourceString} is a full stop.
     */
    public void checkResourceString(final String resourceString) {
        if (StringUtils.isBlank(resourceString)) {
            throw new ResourceStringIsBlankException();
        }
        if (CURRENT_DIRECTORY.equals(resourceString)) {
            throw new ResourceStringIsFullStopException();
        }
    }

    /**
     * Thrown by {@link #checkResourceString(String)} when the string is {@code null}, empty or whitespace.
     */
    public static final class ResourceStringIsBlankException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ResourceStringIsBlankException() {
            super("resource string must not be null, empty, or whitespace");
        }
    }

    /**
     * Thrown by {@link #checkResourceString(String)} when the string is {@code "."}, which names a directory.
     */
    public static final class ResourceStringIsFullStopException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ResourceStringIsFullStopException() {
            super("resource string must not be a full stop");
        }
    }
}
