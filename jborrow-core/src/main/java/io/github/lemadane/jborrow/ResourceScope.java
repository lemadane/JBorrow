package io.github.lemadane.jborrow;

import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.Objects;

/** Thread-confined LIFO cleanup. Registration is not proof of exclusive Java ownership. */
public final class ResourceScope implements AutoCloseable {
    private final Thread thread = Thread.currentThread();
    private final ArrayDeque<AutoCloseable> resources = new ArrayDeque<>();
    private final IdentityHashMap<AutoCloseable, Boolean> registered = new IdentityHashMap<>();
    private boolean closed;

    public <T extends AutoCloseable> T own(T resource) {
        checkThread();
        if (closed) throw new IllegalStateException("Scope is closed");
        Objects.requireNonNull(resource, "resource");
        if (registered.put(resource, Boolean.TRUE) != null)
            throw new IllegalArgumentException("Resource already registered");
        resources.push(resource);
        return resource;
    }

    private void checkThread() {
        if (Thread.currentThread() != thread) throw new IllegalStateException("Scope belongs to another thread");
    }

    @Override public void close() throws Exception {
        checkThread();
        if (closed) return;
        closed = true;
        Throwable failure = null;
        while (!resources.isEmpty()) {
            try { resources.pop().close(); }
            catch (Throwable next) {
                if (failure == null) failure = next;
                else if (failure != next) failure.addSuppressed(next);
            }
        }
        registered.clear();
        if (failure != null) ResourceScope.<Exception>rethrow(failure);
    }

    // Retain even a non-Exception Throwable thrown by third-party bytecode without wrapping it.
    @SuppressWarnings("unchecked")
    private static <E extends Throwable> void rethrow(Throwable failure) throws E {
        throw (E) failure;
    }
}
