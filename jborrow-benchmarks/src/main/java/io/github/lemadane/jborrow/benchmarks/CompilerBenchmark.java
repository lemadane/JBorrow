package io.github.lemadane.jborrow.benchmarks;

import org.openjdk.jmh.annotations.*;
import javax.tools.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
public class CompilerBenchmark {
    @Param({"false", "true"}) public boolean verify;
    private JavaCompiler compiler;
    private Path output;
    private JavaFileObject source;
    @Setup public void setup() throws Exception {
        compiler=ToolProvider.getSystemJavaCompiler();output=Files.createTempDirectory("jborrow-jmh-");
        source=new SimpleJavaFileObject(URI.create("string:///CompileSample.java"),JavaFileObject.Kind.SOURCE) {
            @Override public CharSequence getCharContent(boolean ignore) { return """
                import io.github.lemadane.jborrow.annotations.*;
                public final class CompileSample {
                    static final class Value {int n; @ReadOnly int value(){return n;}}
                    static int work(){@Owned Value value=new Value(); @Borrowed Value reader=value; return reader.value();}
                }
                """; }
        };
    }
    @Benchmark public boolean compile() throws Exception {
        try(var manager=compiler.getStandardFileManager(null,null,null)) {
            var options=new ArrayList<>(List.of("--release","21","-proc:none","-classpath",System.getProperty("java.class.path"),"-d",output.toString()));
            if(verify) options.add("-Xplugin:JBorrow");
            boolean success=compiler.getTask(null,manager,null,options,null,List.of(source)).call();
            if(!success) throw new IllegalStateException("Benchmark input failed compilation");
            return success;
        }
    }
    @TearDown public void cleanup() throws Exception {
        try(var files=Files.walk(output)) {
            for(Path path:files.sorted(Comparator.reverseOrder()).toList())Files.delete(path);
        }
    }
}
