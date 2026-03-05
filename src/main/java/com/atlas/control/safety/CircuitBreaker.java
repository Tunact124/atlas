package com.atlas.control.safety;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Implements the Circuit Breaker pattern to protect failing Atlas subsystems.
 */
public final class CircuitBreaker {

    public enum State { CLOSED, OPEN, HALF_OPEN }

    private static final int DEFAULT_FAILURE_THRESHOLD = 10;
    private static final long DEFAULT_RESET_TIMEOUT_MS = 30000;

    private final String subsystemName;
    private final int failureThreshold;
    private final long resetTimeoutMs;

    private final AtomicReference<State> currentState = new AtomicReference<>(State.CLOSED);
    private final AtomicInteger failureCount = new AtomicInteger(0);
    private volatile long lastFailureTime = 0L;

    public CircuitBreaker(final String subsystemName) {
        this(subsystemName, DEFAULT_FAILURE_THRESHOLD, DEFAULT_RESET_TIMEOUT_MS);
    }

    public CircuitBreaker(final String subsystemName, final int failureThreshold, final long resetTimeoutMs) {
        this.subsystemName = subsystemName;
        this.failureThreshold = failureThreshold;
        this.resetTimeoutMs = resetTimeoutMs;
    }

    public boolean tryAcquirePermission() {
        if (EmergencyMode.isActive()) return false; // Hard-disabled globally

        final State state = this.currentState.get();
        if (state == State.CLOSED) {
            return true;
        }

        if (state == State.OPEN) {
            final long now = System.currentTimeMillis();
            if (now - this.lastFailureTime > this.resetTimeoutMs) {
                return this.currentState.compareAndSet(State.OPEN, State.HALF_OPEN);
            }
            return false;
        }

        return false; // HALF_OPEN only allows the single probe we effectively just granted.
    }

    public void recordSuccess() {
        final State state = this.currentState.get();
        if (state == State.HALF_OPEN) {
            this.currentState.set(State.CLOSED);
            this.failureCount.set(0);
        } else if (state == State.CLOSED) {
            this.failureCount.set(0); 
        }
    }

    public void recordFailure() {
        final State state = this.currentState.get();
        this.lastFailureTime = System.currentTimeMillis();

        if (state == State.CLOSED) {
            if (this.failureCount.incrementAndGet() >= this.failureThreshold) {
                if (this.currentState.compareAndSet(State.CLOSED, State.OPEN)) {
                    EmergencyMode.notifySubsystemFailure(this.subsystemName);
                }
            }
        } else if (state == State.HALF_OPEN) {
            this.currentState.set(State.OPEN);
        }
    }

    public State getState() {
        return this.currentState.get();
    }
}
