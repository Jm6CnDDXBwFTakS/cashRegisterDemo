package com.example.cashregister.core.shared.test;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.io.ByteLimitInputStream;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.core.importer.Location;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.Architectures;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * The architecture of the project, as ArchUnit rules that read the compiled classes: which packages may use which.
 * Every module's {@code ArchitectureTests} checks them against the classes it can see (see
 * {@link ArchitectureTestsBase}), so e.g. tango_lib checks the core and Tango classes, and an application all three
 * layers.
 * <p>
 * The structure they hold:
 * <pre>
 *   app.desktop, app.repl, app.rest   the applications; none uses another
 *   tango                             the Tango library
 *   core                              the core library: shared, money, config, physical, input, calc, output
 * </pre>
 * Each layer may use only those below it, and inside the core each package only those listed before it. Gradle's
 * module dependencies already keep a library from compiling against an application; these rules also hold inside a
 * module, where the compiler allows anything, e.g. {@code core.money} using {@code core.calc}.
 * <p>
 * Why not also the no-argument {@code toString} rule here: a call to it is often not visible in the class file as a
 * call, e.g. string concatenation compiles to {@code invokedynamic}, and a library may call it, e.g. Jackson's
 * {@code ToStringSerializer}; so {@code NoArgToStringCheck} checks it at run time instead.
 */
public final class ArchitectureRules {
    /**
     * The root package of the project; every rule is about classes under it.
     */
    public static final String ROOT_PACKAGE = "com.example.cashregister";
    /**
     * The libraries may not use the applications. Example: a {@code core.calc} class that imports
     * {@code app.rest.ChangeController} breaks it.
     */
    public static final ArchRule LIBRARIES_DO_NOT_USE_APPLICATIONS = noClasses()
            .that()
            .resideInAnyPackage(ROOT_PACKAGE + ".core..", ROOT_PACKAGE + ".tango..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage(ROOT_PACKAGE + ".app..")
            .because("the libraries are shared by every application")
            ;
    /**
     * The core library may not use the Tango library, which is built on it.
     */
    public static final ArchRule CORE_DOES_NOT_USE_TANGO = noClasses()
            .that()
            .resideInAPackage(ROOT_PACKAGE + ".core..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage(ROOT_PACKAGE + ".tango..")
            .because("the Tango library is one input format built on the core, which knows none")
            ;
    /**
     * No application uses another; each is a front end of its own. Empty in a library module, where there is none.
     */
    public static final ArchRule APPLICATIONS_ARE_INDEPENDENT = slices()
            .matching(ROOT_PACKAGE + ".app.(*)..")
            .should()
            .notDependOnEachOther()
            .allowEmptyShould(true)
            ;
    /**
     * No cycle between any two of the project's packages, at any depth, e.g. {@code core.calc} and {@code core.input};
     * a cycle would make two packages one unit that can only be understood, tested and changed together. The pattern
     * {@code (**)} captures the whole package name, so every package is its own slice. A cycle between whole modules
     * that runs through different subpackages, e.g. core to tango and back, is not a package cycle; rules such as
     * {@link #CORE_DOES_NOT_USE_TANGO} catch that.
     */
    public static final ArchRule NO_CYCLES = slices()
            .matching(ROOT_PACKAGE + ".(**)")
            .should()
            .beFreeOfCycles()
            ;
    /**
     * The core packages, in order: each may use only those before it. Example: {@code physical} may use
     * {@code money} and {@code config}, but not {@code input}, whose args it would otherwise have to know.
     * {@code shared} holds no domain code and may use none of them.
     */
    public static final ArchRule CORE_LAYERS = Architectures.layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .layer("shared").definedBy(ROOT_PACKAGE + ".core.shared..")
            .layer("money").definedBy(ROOT_PACKAGE + ".core.money..")
            .layer("config").definedBy(ROOT_PACKAGE + ".core.config..")
            .layer("physical").definedBy(ROOT_PACKAGE + ".core.physical..")
            .layer("input").definedBy(ROOT_PACKAGE + ".core.input..")
            .layer("calc").definedBy(ROOT_PACKAGE + ".core.calc..")
            .layer("output").definedBy(ROOT_PACKAGE + ".core.output..")
            .whereLayer("shared").mayNotAccessAnyLayer()
            .whereLayer("money").mayOnlyAccessLayers("shared")
            .whereLayer("config").mayOnlyAccessLayers("shared", "money")
            .whereLayer("physical").mayOnlyAccessLayers("shared", "money", "config")
            .whereLayer("input").mayOnlyAccessLayers("shared", "money", "config", "physical")
            .whereLayer("calc").mayOnlyAccessLayers("shared", "money", "config", "physical", "input")
            .whereLayer("output").mayOnlyAccessLayers("shared", "money", "config", "physical", "input", "calc")
            ;
    /**
     * Every exception of the project extends {@link CashRegisterExceptionBase}, so the project's own failures can be
     * told apart from any library's, and its subclass {@code InvalidInputExceptionBase} says whose fault one is. The
     * exceptions are those of {@link ByteLimitInputStream}, e.g. {@link ByteLimitInputStream.ByteLimitExceededException},
     * which are {@link java.io.IOException}s because an input stream may only throw those.
     */
    public static final ArchRule EXCEPTIONS_EXTEND_PROJECT_BASE = classes()
            .that()
            .areAssignableTo(Throwable.class)
            .and()
            .resideInAPackage(ROOT_PACKAGE + "..")
            .and()
            .doNotBelongToAnyOf(ByteLimitInputStream.class)
            .should()
            .beAssignableTo(CashRegisterExceptionBase.class)
            ;

    /**
     * Not instantiable: constants and a factory only.
     */
    private ArchitectureRules() {
    }

    /**
     * Imports the project's own classes on the class path: the main classes of this module and of the modules it
     * depends on, without tests or test fixtures, whose helpers need not follow the rules.
     *
     * @return The classes under {@link #ROOT_PACKAGE}.
     */
    public static JavaClasses importProjectClasses() {
        return new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .withImportOption((final Location location) -> {
                    return ! location.contains("testFixtures") && ! location.contains("test-fixtures");
                })
                .importPackages(ROOT_PACKAGE)
                ;
    }
}
