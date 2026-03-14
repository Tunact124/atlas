package com.atlas.config;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
@Documented
public @interface ReloadCategory {
    
    Type value();

    enum Type {
         
        HOT,

        WARM,

        COLD
    }
}
