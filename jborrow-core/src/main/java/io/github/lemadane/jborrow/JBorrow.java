package io.github.lemadane.jborrow;

import io.github.lemadane.jborrow.annotations.Move;

/** Zero-copy ownership intrinsic and deterministic resource scopes. */
public final class JBorrow {
    private JBorrow() {}

    /** Returns the identical reference. Static verification invalidates the source binding. */
    @Move
    public static <T> T move(T value) { return value; }

    /** Runs an action, closing all registered resources even if the action throws. */
    public static void scope(ScopedAction action) throws Exception {
        try (var scope = new ResourceScope()) { action.run(scope); }
    }

    @FunctionalInterface
    public interface ScopedAction {
        void run(ResourceScope scope) throws Exception;
    }
}
