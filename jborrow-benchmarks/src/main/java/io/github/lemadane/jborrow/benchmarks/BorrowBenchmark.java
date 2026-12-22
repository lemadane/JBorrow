package io.github.lemadane.jborrow.benchmarks;

import io.github.lemadane.jborrow.annotations.*;
import io.github.lemadane.jborrow.JBorrow;
import io.github.lemadane.jborrow.runtime.OwnedBuffer;
import org.openjdk.jmh.annotations.*;
import java.util.concurrent.TimeUnit;

/** Each payload benchmark constructs private data and computes the same four-byte sum. */
@State(Scope.Thread)
@BenchmarkMode({Mode.Throughput, Mode.AverageTime})
@OutputTimeUnit(TimeUnit.MICROSECONDS)
public class BorrowBenchmark {
    @Param({"7"}) public byte value;
    public static final class Payload {
        final byte a, b, c, d;
        public Payload(byte v) { a=v; b=v; c=v; d=v; }
        @ReadOnly public int sum() { return a+b+c+d; }
    }
    @Benchmark public int conventionalSharing() {
        Payload payload = new Payload(value);
        return sum(payload);
    }
    private static int sum(Payload payload) { return payload.sum(); }

    @Benchmark public int defensiveCopy() {
        Payload original = new Payload(value);
        Payload copy = new Payload(original.a);
        return sum(copy);
    }
    @Benchmark public int compileTimeVerified() {
        @Owned Payload owner = new Payload(value);
        @Borrowed Payload reader = owner;
        return reader.sum();
    }
    @Benchmark public int runtimeVerified() {
        var owner = OwnedBuffer.allocate(4);
        try(var writer=owner.borrowMut()) {
            for(int i=0;i<4;i++) writer.set(i,value);
        }
        try(var reader=owner.borrow()) {
            return reader.get(0)+reader.get(1)+reader.get(2)+reader.get(3);
        }
    }
    public static final class Resource implements AutoCloseable {
        int value;
        @Override public void close() { value++; }
    }
    @Benchmark public int tryWithResources() {
        var first=new Resource(); var second=new Resource();
        try(first;second) { return first.value+second.value; }
    }
}
