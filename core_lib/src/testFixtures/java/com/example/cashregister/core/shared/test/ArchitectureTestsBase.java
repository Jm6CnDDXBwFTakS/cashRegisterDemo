package com.example.cashregister.core.shared.test;

import com.tngtech.archunit.core.domain.JavaClasses;
import org.junit.jupiter.api.Test;

/**
 * The tests of {@link ArchitectureRules}, one per rule, for every module: a module's {@code ArchitectureTests} extends
 * this class and adds nothing, and JUnit runs these inherited tests against the classes that module can see. Example:
 * rest_demo_app's run checks that its controller uses no other application, and that no core class uses it.
 */
public abstract class ArchitectureTestsBase {
    /**
     * The project's classes visible to the module; imported once per test JVM, as importing reads every class file.
     * Static because JUnit creates a new instance for each test method: an instance field would import them again
     * for every test. A static field of this base is set once however many subclasses there are, and each module's
     * tests run in their own JVM, so that is once per module.
     */
    private static final JavaClasses CLASSES = ArchitectureRules.importProjectClasses();

    /**
     * Creates the base part of a subclass; only subclasses call it.
     */
    protected ArchitectureTestsBase() {
    }

    /**
     * See {@link ArchitectureRules#LIBRARIES_DO_NOT_USE_APPLICATIONS}.
     */
    @Test
    public void librariesDoNotUseApplications_test() {
        ArchitectureRules.LIBRARIES_DO_NOT_USE_APPLICATIONS.check(CLASSES);
    }

    /**
     * See {@link ArchitectureRules#CORE_DOES_NOT_USE_TANGO}.
     */
    @Test
    public void coreDoesNotUseTango_test() {
        ArchitectureRules.CORE_DOES_NOT_USE_TANGO.check(CLASSES);
    }

    /**
     * See {@link ArchitectureRules#APPLICATIONS_ARE_INDEPENDENT}.
     */
    @Test
    public void applicationsAreIndependent_test() {
        ArchitectureRules.APPLICATIONS_ARE_INDEPENDENT.check(CLASSES);
    }

    /**
     * See {@link ArchitectureRules#NO_CYCLES}.
     */
    @Test
    public void noCycles_test() {
        ArchitectureRules.NO_CYCLES.check(CLASSES);
    }

    /**
     * See {@link ArchitectureRules#CORE_LAYERS}.
     */
    @Test
    public void coreLayers_test() {
        ArchitectureRules.CORE_LAYERS.check(CLASSES);
    }

    /**
     * See {@link ArchitectureRules#EXCEPTIONS_EXTEND_PROJECT_BASE}.
     */
    @Test
    public void exceptionsExtendProjectBase_test() {
        ArchitectureRules.EXCEPTIONS_EXTEND_PROJECT_BASE.check(CLASSES);
    }
}
