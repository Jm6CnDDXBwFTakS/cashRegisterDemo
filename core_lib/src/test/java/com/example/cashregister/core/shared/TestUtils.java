package com.example.cashregister.core.shared;

import org.springframework.stereotype.Component;

import java.net.URL;

/**
 * Test helper shared by the tests: gives a resource name that no resource has. A Spring component, so tests can
 * autowire it.
 */
@Component(TestUtils.QUALIFIER)
public class TestUtils {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "TestUtils";

    /**
     * Gives a resource name that no resource on the class path has, checked, e.g. for tests of a missing resource.
     * <p>
     * The name is checked at the class path root, as {@code "/" + name}, because that is where the callers look it up:
     * Spring's resource loading and {@code new ClassPathResource(name)} read a name without a leading slash from the
     * root. A plain {@code getClass().getResource(name)} would look only in this class's package.
     * <p>
     * A fixed name, checked once, rather than random names tried until one is missing: a check that is wrong, e.g. a
     * class loader that finds every name, fails here instead of looping forever.
     *
     * @return A resource name that does not exist.
     *
     * @throws IllegalStateException When a resource of that name exists after all.
     */
    public String generateNonExistentResourceName() {
        final String resourceName = "no-such-resource-for-the-cash-register-tests.txt";
        final URL url = this.getClass().getResource("/" + resourceName);
        if (url != null) {
            throw new IllegalStateException("a resource that a test needs to be missing exists: " + url);
        }
        return resourceName;
    }
}
