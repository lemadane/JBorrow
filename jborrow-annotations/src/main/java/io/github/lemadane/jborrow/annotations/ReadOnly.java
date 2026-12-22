package io.github.lemadane.jborrow.annotations;

import java.lang.annotation.*;

/** Receiver effect contract: no mutation or receiver escape. Annotations are enforced only with the JBorrow compiler plugin. */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.METHOD})
public @interface ReadOnly {}
