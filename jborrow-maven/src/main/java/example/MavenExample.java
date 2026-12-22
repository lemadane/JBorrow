package example;
import io.github.lemadane.jborrow.annotations.*;
public final class MavenExample {
    static final class Counter {
        int value;
        @ReadOnly int get() { return value; }
    }
    public static int value() {
        @Owned Counter counter = new Counter();
        @Borrowed Counter reader = counter;
        return reader.get();
    }
}
