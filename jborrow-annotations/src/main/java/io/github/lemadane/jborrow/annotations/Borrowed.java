package io.github.lemadane.jborrow.annotations;

import java.lang.annotation.*;

/** Read-only lexical borrow. The reference cannot escape. Annotations are enforced only with the JBorrow compiler plugin. */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE_USE, ElementType.LOCAL_VARIABLE, ElementType.PARAMETER})
public @interface Borrowed {}
