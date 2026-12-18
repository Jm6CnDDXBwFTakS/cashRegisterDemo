package com.example.cashregister.tango;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.ComponentScan;

/**
 * Spring test configuration for the Tango library tests: scans the project root, i.e. the core and Tango libraries.
 */
@SpringBootConfiguration
@ComponentScan(basePackages = "com.example.cashregister")
public class TestConfig {

}
