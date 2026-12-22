package io.github.lemadane.jborrow.annotations;

import java.lang.annotation.*;

/** Exclusive local owner; aliases require a lexical borrow or explicit move. Annotations are enforced only with the JBorrow compiler plugin. */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE_USE, ElementType.LOCAL_VARIABLE, ElementType.PARAMETER, ElementType.FIELD})
public @interface Owned {}
