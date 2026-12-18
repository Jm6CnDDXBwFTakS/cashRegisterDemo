/**
 * Helpers with no knowledge of money or change, which every other core package may use: the exception bases and the
 * rule for whose fault a failure is ({@code exceptions}), bounded and mockable I/O ({@code io}), strict amount parsing
 * ({@code math}), and small helpers for collections, JSON, properties files and resources.
 * <p>
 * The bottom layer of core_lib, so it depends on no other core package; see {@link com.example.cashregister.core.calc}
 * for the layers above it.
 */
package com.example.cashregister.core.shared;
