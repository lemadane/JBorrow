package io.github.lemadane.jborrow.annotations;

import java.lang.annotation.*;

/** Reference belongs to a resource scope and may not escape it. Annotations are enforced only with the JBorrow compiler plugin. */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE_USE, ElementType.LOCAL_VARIABLE, ElementType.PARAMETER})
public @interface Scoped {}
