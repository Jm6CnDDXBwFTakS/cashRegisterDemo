package com.example.cashregister.core;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.ComponentScan;

/**
 * Spring configuration for the core library tests: scans the project root, which here holds only the core library.
 */
@SpringBootConfiguration
@ComponentScan(basePackages = "com.example.cashregister")
public class TestConfig {

}
