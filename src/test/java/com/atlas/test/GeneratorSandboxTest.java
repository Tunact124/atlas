package com.atlas.test;

import org.junit.jupiter.api.Test;
import java.time.Duration;
import static org.junit.jupiter.api.Assertions.*;
import com.atlas.api.sandbox.GeneratorSandbox;

class GeneratorSandboxTest {

    @Test
    void testSuccessfulExecution() {
        var result = GeneratorSandbox.execute("test_gen", () -> "Success");
        assertTrue(result.isSuccess());
        assertEquals("Success", result.value());
    }

    @Test
    void testTimeoutExecution() {
        var result = GeneratorSandbox.execute("test_gen_timeout", () -> {
            try { Thread.sleep(2000); } catch (InterruptedException e) {}
            return "Too late";
        }, Duration.ofMillis(50));
        
        assertFalse(result.isSuccess());
        assertTrue(result.timedOut());
        assertNull(result.value());
    }
}
