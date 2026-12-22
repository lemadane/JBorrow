package io.github.lemadane.jborrow.annotations;

import java.lang.annotation.*;

/** Transfers ownership to the callee; the argument becomes moved. Annotations are enforced only with the JBorrow compiler plugin. */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.PARAMETER})
public @interface Consumes {}
