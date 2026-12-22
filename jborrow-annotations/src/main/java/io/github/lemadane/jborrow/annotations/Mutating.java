package io.github.lemadane.jborrow.annotations;

import java.lang.annotation.*;

/** Receiver effect contract: scalar state may change, but receiver cannot escape. Annotations are enforced only with the JBorrow compiler plugin. */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.METHOD})
public @interface Mutating {}
