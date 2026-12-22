package io.github.lemadane.jborrow.annotations;

import java.lang.annotation.*;

/** Marks a transfer operation; only the built-in JBorrow.move intrinsic is supported. Annotations are enforced only with the JBorrow compiler plugin. */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.METHOD})
public @interface Move {}
