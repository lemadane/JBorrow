package io.github.lemadane.jborrow.annotations;

import java.lang.annotation.*;

/** Declares a non-escaping contract, subject to verification; never grants trust by itself. Annotations are enforced only with the JBorrow compiler plugin. */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.CONSTRUCTOR, ElementType.METHOD, ElementType.PARAMETER})
public @interface NoEscape {}
