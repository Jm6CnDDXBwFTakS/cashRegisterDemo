package com.example.cashregister.app.desktop;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.ComponentScan;

/**
 * Spring configuration for the desktop demo app tests: scans the project root, i.e. the core and Tango libraries and
 * this application, {@link DesktopApplication} included, so the tests get the same auto-configuration as the
 * application.
 */
@SpringBootConfiguration
@ComponentScan(basePackages = "com.example.cashregister")
public class TestConfig {

}
