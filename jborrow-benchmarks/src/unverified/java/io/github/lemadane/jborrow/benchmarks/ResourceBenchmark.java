package io.github.lemadane.jborrow.benchmarks;
import io.github.lemadane.jborrow.JBorrow;
import org.openjdk.jmh.annotations.*;
import java.util.concurrent.TimeUnit;
@State(Scope.Thread)
@BenchmarkMode({Mode.Throughput,Mode.AverageTime})
@OutputTimeUnit(TimeUnit.MICROSECONDS)
public class ResourceBenchmark {
    static final class Resource implements AutoCloseable { int closed; public void close(){closed++;} }
    @Benchmark public int conventional() {
        var a=new Resource();var b=new Resource();
        try(a;b) {} return a.closed+b.closed;
    }
    @Benchmark public int scoped() throws Exception {
        var a=new Resource();var b=new Resource();
        JBorrow.scope(scope->{scope.own(a);scope.own(b);});
        return a.closed+b.closed;
    }
}
