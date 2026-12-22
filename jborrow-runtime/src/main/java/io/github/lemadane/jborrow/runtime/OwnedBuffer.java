package io.github.lemadane.jborrow.runtime;

import java.util.Objects;

/**
 * Optional, thread-confined borrowing over private byte storage.
 * Handles expose scalar operations only, so callbacks and raw arrays cannot leak aliases.
 */
public final class OwnedBuffer {
    private final Thread thread;
    private byte[] data;
    private int readers;
    private boolean writer;
    private boolean moved;

    private OwnedBuffer(byte[] privateData) { data = privateData; thread = Thread.currentThread(); }

    /** Copies caller-owned storage once to establish exclusive ownership. */
    public static OwnedBuffer copyOf(byte[] data) { return new OwnedBuffer(Objects.requireNonNull(data).clone()); }

    public static OwnedBuffer allocate(int size) { return new OwnedBuffer(new byte[size]); }

    private void check() {
        if (Thread.currentThread() != thread) throw new IllegalStateException("Owner belongs to another thread");
        if (moved) throw new IllegalStateException("Ownership was transferred");
    }

    public ReadBorrow borrow() {
        check();
        if (writer) throw new IllegalStateException("An exclusive borrow is active");
        if (readers == Integer.MAX_VALUE) throw new IllegalStateException("Too many active readers");
        readers++;
        return new ReadBorrow();
    }

    public WriteBorrow borrowMut() {
        check();
        if (writer || readers != 0) throw new IllegalStateException("A conflicting borrow is active");
        writer = true;
        return new WriteBorrow();
    }

    /** Transfers storage without copying. This operation does not transfer thread affinity. */
    public OwnedBuffer move() {
        check();
        if (writer || readers != 0) throw new IllegalStateException("Cannot transfer while borrowed");
        var next = new OwnedBuffer(data);
        data = null;
        moved = true;
        return next;
    }

    public final class ReadBorrow implements AutoCloseable {
        private boolean closed;
        private ReadBorrow() {}
        private void active() { check(); if (closed) throw new IllegalStateException("Borrow is closed"); }
        public int size() { active(); return data.length; }
        public byte get(int index) { active(); return data[index]; }
        @Override public void close() {
            check();
            if (!closed) { closed = true; readers--; }
        }
    }

    public final class WriteBorrow implements AutoCloseable {
        private boolean closed;
        private WriteBorrow() {}
        private void active() { check(); if (closed) throw new IllegalStateException("Borrow is closed"); }
        public int size() { active(); return data.length; }
        public byte get(int index) { active(); return data[index]; }
        public void set(int index, byte value) { active(); data[index] = value; }
        @Override public void close() {
            check();
            if (!closed) { closed = true; writer = false; }
        }
    }
}
