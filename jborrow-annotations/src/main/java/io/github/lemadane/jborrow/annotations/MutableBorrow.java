package io.github.lemadane.jborrow.annotations;

import java.lang.annotation.*;

/** Exclusive lexical borrow. Owner access is suspended. Annotations are enforced only with the JBorrow compiler plugin. */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE_USE, ElementType.LOCAL_VARIABLE, ElementType.PARAMETER})
public @interface MutableBorrow {}
