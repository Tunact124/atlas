package com.atlas.api.generator;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Documented
public @interface AtlasApiVersion {
    int min();
    int max();
}
