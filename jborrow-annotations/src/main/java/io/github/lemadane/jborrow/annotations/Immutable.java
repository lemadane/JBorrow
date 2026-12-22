package io.github.lemadane.jborrow.annotations;

import java.lang.annotation.*;

/** Deep immutability declaration, checked structurally when used. Annotations are enforced only with the JBorrow compiler plugin. */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE})
public @interface Immutable {}
