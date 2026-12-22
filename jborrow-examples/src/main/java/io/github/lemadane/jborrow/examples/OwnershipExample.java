package io.github.lemadane.jborrow.examples;

import io.github.lemadane.jborrow.JBorrow;
import io.github.lemadane.jborrow.annotations.*;
import io.github.lemadane.jborrow.runtime.OwnedBuffer;

public final class OwnershipExample {
    public static final class User {
        private String name;
        public User(String name) { this.name = name; }
        @ReadOnly public String name() { return name; }
        @Mutating public void rename(String value) { name = value; }
    }

    public static void main(String[] args) throws Exception {
        @Owned User user = new User("Lemuel");
        {
            @Borrowed User reader = user;
            System.out.println(reader.name());
        }
        {
            @MutableBorrow User editor = user;
            editor.rename("Mel");
        }
        @Owned User next = JBorrow.move(user);
        String snapshot = next.name();
        Thread.startVirtualThread(() -> System.out.println(snapshot)).join();
        var buffer = OwnedBuffer.allocate(1);
        try (var writer = buffer.borrowMut()) { writer.set(0, (byte)42); }
        try (var reader = buffer.borrow()) { System.out.println(reader.get(0)); }
    }
}
