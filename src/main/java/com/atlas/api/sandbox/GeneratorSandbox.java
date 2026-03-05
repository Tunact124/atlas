package com.atlas.api.sandbox;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/**
 * Executes third-party generator code in a tightly controlled scope.
 * Utilizes Java 21 StructuredTaskScope for strict timeouts and thread lifecycle management.
 */
public final class GeneratorSandbox {

    private static final Duration DEFAULT_TIMEOUT = Duration.ofMillis(500);

    private GeneratorSandbox() {
        throw new AssertionError("Utility class");
    }

    public record SandboxResult<T>(T value, Throwable error, boolean timedOut) {
        public boolean isSuccess() {
            return this.error == null && !this.timedOut;
        }
    }

    @SuppressWarnings("preview")
    public static <T> SandboxResult<T> execute(final String generatorId, final Supplier<T> task) {
        return execute(generatorId, task, DEFAULT_TIMEOUT);
    }

    @SuppressWarnings("preview")
    public static <T> SandboxResult<T> execute(final String generatorId, final Supplier<T> task, final Duration timeout) {
        Objects.requireNonNull(generatorId, "Generator ID cannot be null");
        Objects.requireNonNull(task, "Task supplier cannot be null");
        Objects.requireNonNull(timeout, "Timeout cannot be null");

        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("Timeout must be strictly positive");
        }

        // ShutdownOnFailure transparently bubbles subtask exceptions or interrupts the worker on timeout
        try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
            final StructuredTaskScope.Subtask<T> subtask = scope.fork(task::get);
            
            try {
                scope.joinUntil(Instant.now().plus(timeout));
                scope.throwIfFailed(); // Propagates inner execution exceptions safely
                
                return new SandboxResult<>(subtask.get(), null, false);
            } catch (final TimeoutException e) {
                // Shut down scope to softly interrupt the runaway worker
                scope.shutdown();
                return new SandboxResult<>(null, e, true);
            } catch (final Throwable t) {
                return new SandboxResult<>(null, t, false);
            }
        }
    }
}
