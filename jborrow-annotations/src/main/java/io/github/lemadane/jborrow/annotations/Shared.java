package io.github.lemadane.jborrow.annotations;

import java.lang.annotation.*;

/** Sharing is allowed only for verified immutable values. Annotations are enforced only with the JBorrow compiler plugin. */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE_USE, ElementType.LOCAL_VARIABLE, ElementType.PARAMETER})
public @interface Shared {}
