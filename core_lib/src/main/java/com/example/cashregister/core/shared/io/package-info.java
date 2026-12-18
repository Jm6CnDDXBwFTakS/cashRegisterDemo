/**
 * Input and output that is bounded and testable:
 * <ul>
 *   <li>{@link ByteLimitInputStream} stops reading past a byte limit, so a huge input fails early.</li>
 *   <li>{@link FilesWrapper}, {@link IOUtilsWrapper} and {@link WriterWrapper} wrap the library calls made through
 *   them, so each failure names the call, and a test can make a call fail with a mock or spy.</li>
 *   <li>{@link Closing} closes a resource after use and keeps the first failure, as try-with-resources does.</li>
 *   <li>{@link NativeEncoding} checks that the operating system's text encoding is UTF-8.</li>
 *   <li>{@link StrictUtf8Reader} reads input as strict UTF-8, failing on bytes that are not valid UTF-8.</li>
 * </ul>
 */
package com.example.cashregister.core.shared.io;
