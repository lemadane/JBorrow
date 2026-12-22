package io.github.lemadane.jborrow.compiler;
/** Conservative lattice for an ownership binding. */
public enum OwnershipState { OWNED, IMMUTABLY_BORROWED, MUTABLY_BORROWED, MOVED, INVALID, UNKNOWN }
