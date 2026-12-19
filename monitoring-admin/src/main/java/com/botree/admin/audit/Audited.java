package com.botree.admin.audit;

import java.lang.annotation.*;

/** Marks a controller/service method as audited. Aspect writes a bt_audit_log row on success. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Audited {
    String action();
    String targetType() default "";
}
