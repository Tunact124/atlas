package com.atlas.api.generator;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Documented
public @interface GeneratorCapability {
    ThreadSafety level();
    
    enum ThreadSafety {
        SINGLE_THREADED,
        THREAD_SAFE_WITH_ISOLATION,
        THREAD_SAFE
    }
}
