package com.example.cashregister.core.shared.exceptions;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Helpers for {@link Throwable#addSuppressed(Throwable)}, used where a resource is closed after a failure and the
 * close may fail too.
 * <p>
 * The concept: when cleanup after a failure fails as well, the first failure is the one that explains what went wrong,
 * so it is thrown and the cleanup failure rides along as suppressed, the way try-with-resources does it. Example: a
 * write fails because the disk is full, and the close, which flushes, fails too; the caller gets the write failure,
 * with the close failure in {@link Throwable#getSuppressed()}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SuppressedExceptions {
    /**
     * Adds {@code suppressed} to {@code failure} as a suppressed exception, unless both are the very same object.
     * <p>
     * Why the check: {@link Throwable#addSuppressed(Throwable)} throws an {@link IllegalArgumentException} when a
     * throwable is asked to suppress itself, with that throwable as its cause. The caller would then get the
     * {@code IllegalArgumentException} in place of {@code failure}, so an {@link Error} would turn into an ordinary
     * exception, which code that catches {@link Exception} would handle like any other failure.
     * <p>
     * It can happen because, for some kinds of {@link OutOfMemoryError} the JVM raises itself, e.g. when the Java heap
     * is exhausted or an array is larger than the JVM allows, HotSpot throws objects it built in advance, since there
     * may be no memory left to build one; after the first few, it throws the very same object each time. (Other kinds,
     * e.g. when no native thread can be created, and ones thrown from Java code, e.g. for a direct buffer, are built
     * new each time.) So a write and the close after it can both fail with the same object. Example, on JDK 25 with
     * {@code -Xmx32m}: seven tries to allocate a too-large array throw four different errors, then the same one three
     * times.
     * <p>
     * Example: {@code add(writeFailure, closeFailure)} adds {@code closeFailure}; {@code add(error, error)} does
     * nothing, and {@code error} is still thrown as it is.
     *
     * @param failure The failure that will be thrown.
     * @param suppressed The later failure, e.g. from closing, to keep with it.
     */
    public static void add(final Throwable failure, final Throwable suppressed) {
        if (suppressed != failure) {
            failure.addSuppressed(suppressed);
        }
    }
}
