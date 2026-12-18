package com.example.cashregister.app.desktop;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * The application's {@link ApplicationRunner}: Spring Boot calls {@link #run(ApplicationArguments)} once the context
 * has started, with the command-line arguments, e.g. {@code --inputFile=sample.json}, and this hands them to
 * {@link DesktopWorkflow}, which does the work. Kept this thin so tests can turn it off and call the workflow
 * themselves; see {@link DesktopWorkflow}.
 * <p>
 * Created only when {@link #ENABLED_PROPERTY_NAME} is missing or {@code true} in any case (e.g. {@code TRUE}, since
 * Spring Boot compares {@code havingValue} ignoring case); any other value, e.g. {@code false} or {@code off}, leaves
 * it out. Why a switch: Spring Boot runs every runner when a context starts, so without it every test context would
 * run the demo on the test file dialog's file and open a real, maximized window with {@code EXIT_ON_CLOSE}. The test
 * configuration sets it to {@code false}; the application never does.
 */
@Component(DesktopRunner.QUALIFIER)
@ConditionalOnProperty(name = DesktopRunner.ENABLED_PROPERTY_NAME, havingValue = "true", matchIfMissing = true)
final class DesktopRunner implements ApplicationRunner {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.desktop.DesktopRunner";
    /**
     * The Spring property that turns this runner off when set to anything but {@code true} in any case, e.g.
     * {@code cashregister.desktop.runner.enabled=false}; missing means on.
     */
    static final String ENABLED_PROPERTY_NAME = "cashregister.desktop.runner.enabled";
    /**
     * See {@link DesktopWorkflow}.
     */
    private final DesktopWorkflow desktopWorkflow;

    /**
     * Autowired constructor.
     *
     * @param desktopWorkflow See {@link DesktopWorkflow}.
     */
    @Autowired
    private DesktopRunner(final DesktopWorkflow desktopWorkflow) {
        this.desktopWorkflow = desktopWorkflow;
    }

    /**
     * Runs the demo's workflow.
     *
     * @param args Per {@link ApplicationRunner#run(ApplicationArguments)}.
     */
    @Override
    public void run(final ApplicationArguments args) {
        this.desktopWorkflow.run(args);
    }
}
