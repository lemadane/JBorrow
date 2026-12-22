package io.github.lemadane.jborrow.compiler;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import javax.tools.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

class CompilerTest {
    @TempDir Path output;
    private static final String PREFIX = """
        import io.github.lemadane.jborrow.annotations.*;
        import io.github.lemadane.jborrow.JBorrow;
        public final class Sample {
            static final class Box {
                int value;
                Box(int n) { this.value = n; }
                @ReadOnly int value() { return value; }
                @Mutating void set(int n) { value = n; }
            }
            static void read(@Borrowed Box b) { int x = b.value(); }
            static void edit(@MutableBorrow Box b) { b.set(3); }
            static void consume(@Consumes Box b) { b.set(4); }
            static void pair(@Borrowed Box a, @MutableBorrow Box b) { b.set(a.value()); }
            static Box stored;
        """;
    private record Result(boolean success, List<Diagnostic<? extends JavaFileObject>> diagnostics) {
        String messages() { return diagnostics.toString(); }
    }
    private Result compile(String source, String options) throws Exception {
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        var file = new SimpleJavaFileObject(URI.create("string:///Sample.java"), JavaFileObject.Kind.SOURCE) {
            @Override public CharSequence getCharContent(boolean ignore) { return source; }
        };
        try (var manager = compiler.getStandardFileManager(diagnostics, null, null)) {
            var args = List.of("--release", "21", "-classpath", System.getProperty("java.class.path"),
                "-d", output.toString(), "-Xplugin:JBorrow" + options);
            boolean success = compiler.getTask(null, manager, diagnostics, args, null, List.of(file)).call();
            return new Result(success, diagnostics.getDiagnostics());
        }
    }
    private String method(String body) { return PREFIX + "static void test(boolean flag) { " + body + " }}"; }
    static Stream<String> validBodies() {
        return Stream.of(
            "@Owned Box b = new Box(1); int n = b.value(); b.set(n + 1);",
            "@Owned Box b = new Box(1); { @Borrowed Box r = b; @Borrowed Box s = b; int n = r.value() + s.value(); } b.set(2);",
            "@Owned Box b = new Box(1); { @MutableBorrow Box w = b; w.set(2); } b.set(3);",
            "@Owned Box b = new Box(1); @Owned Box c = JBorrow.move(b); c.set(2); b = new Box(3); b.set(4);",
            "@Owned Box b = new Box(1); read(b); edit(b); consume(b);",
            "@Owned Box b = new Box(1); if (flag) { read(b); } else { edit(b); } b.set(3);",
            "@Owned Box b = new Box(1); if (flag) { consume(b); return; } b.set(3);",
            "@Owned Box b = new Box(1); for (int i=0; i<3; i++) { @Borrowed Box r=b; int n=r.value(); } b.set(2);",
            "@Owned Box b = new Box(1); while(flag) { b.set(2); flag=false; } read(b);",
            "@Owned Box b = new Box(1); do { b.set(2); } while(false); read(b);",
            "@Owned Box b = new Box(1); int n = flag ? b.value() : 0;",
            "String name = \"safe\"; Thread.startVirtualThread(() -> System.out.println(name));",
            "@Shared String name = \"safe\"; Runnable task = () -> System.out.println(name);",
            "java.util.List<String> names = new java.util.ArrayList<>(); names.add(\"ordinary Java\");",
            "@Owned Box b = new Box(1); { @Borrowed Box r=b; int x=r.value; } b.value++;",
            "@Owned Box b = new Box(1); @Owned Box c = new Box(2); pair(b,c);",
            "@Owned Box b = new Box(1); { @MutableBorrow Box w=b; edit(w); } read(b);",
            "@Owned Box b = new Box(1); Runnable r = () -> { @Owned Box x = new Box(2); x.set(3); }; read(b);"
        );
    }
    @ParameterizedTest @MethodSource("validBodies") void acceptsVerifiedPrograms(String body) throws Exception {
        var result = compile(method(body), ""); assertTrue(result.success, result.messages());
    }
    static Stream<String[]> invalidBodies() {
        return Stream.of(
            new String[]{"@Owned Box b=new Box(1); Box alias=b;", "JB004"},
            new String[]{"Box b=new Box(1); read(b);", "JB007"},
            new String[]{"@Owned Box b=new Box(1); Box alias=(b=new Box(2));", "JB004"},
            new String[]{"@Owned Box b=new Box(1); System.out.println(b=new Box(2));", "JB004"},
            new String[]{"read(new Box(1));", "JB007"},
            new String[]{"outer: {if(flag)break outer;return;} @Owned Box b=new Box(1);Box alias=b;", "JB004"},
            new String[]{"Box b=new @Owned Box(1);", "JB010"},
            new String[]{"java.util.List<@Owned Box> list = java.util.List.of();", "JB010"},
            new String[]{"switch(flag?1:0){case 0:return;default:break;} @Owned Box b=new Box(1); Box alias=b;", "JB004"},
            new String[]{"@Owned Box b=new Box(1); JBorrow.scope(scope->{});", "JB010"},
            new String[]{"@Owned Box b=new Box(1); @Owned Box a=b;", "JB008"},
            new String[]{"@Owned Box b=new Box(1); @Owned Box c=JBorrow.move(b); b.value();", "JB001"},
            new String[]{"@Owned Box b=new Box(1); consume(b); @Borrowed Box r=b;", "JB001"},
            new String[]{"@Owned Box b=new Box(1); @Borrowed Box r=b; b.set(2);", "JB002"},
            new String[]{"@Owned Box b=new Box(1); @Borrowed Box r=b; r.set(2);", "JB005"},
            new String[]{"@Owned Box b=new Box(1); @MutableBorrow Box w=b; @MutableBorrow Box x=b;", "JB003"},
            new String[]{"@Owned Box b=new Box(1); @MutableBorrow Box w=b; @Borrowed Box r=b;", "JB003"},
            new String[]{"@Owned Box b=new Box(1); @MutableBorrow Box w=b; b.value();", "JB003"},
            new String[]{"@Owned Box b=new Box(1); @Borrowed Box r=b; @Owned Box c=JBorrow.move(b);", "JB002"},
            new String[]{"@Owned Box b=new Box(1); @Borrowed Box r=b; stored=r;", "JB004"},
            new String[]{"@Owned Box b=new Box(1); Object[] a={b};", "JB004"},
            new String[]{"@Owned Box b=new Box(1); java.util.List.of(b);", "JB007"},
            new String[]{"@Owned Box b=new Box(1); System.out.println(b);", "JB007"},
            new String[]{"@Owned Box b=new Box(1); Runnable r=()->b.set(2);", "JB006"},
            new String[]{"@Owned Box b=new Box(1); Thread.startVirtualThread(()->b.set(2));", "JB006"},
            new String[]{"@Owned Box b=new Box(1); java.util.concurrent.CompletableFuture.runAsync(()->b.set(2));", "JB006"},
            new String[]{"@Owned Box b=new Box(1); java.util.function.IntSupplier r=b::value;", "JB006"},
            new String[]{"@Owned Box b=new Box(1); Object r=new Object(){int n=b.value();};", "JB006"},
            new String[]{"@Owned Box b=new Box(1); if(flag) consume(b); b.set(2);", "JB001"},
            new String[]{"@Owned Box b=new Box(1); while(flag) { consume(b); }", "JB001"},
            new String[]{"@Owned Box b=new Box(1); for(int i=0;i<2;i++) consume(b);", "JB001"},
            new String[]{"@Owned Box b=new Box(1); try { read(b); } finally { b.set(2); }", "JB010"},
            new String[]{"@Owned Box b=new Box(1); switch(1) {default: b.set(2);}", "JB010"},
            new String[]{"@Owned Box b=new Box(1); int n=switch(1) {default -> b.value();};", "JB010"},
            new String[]{"@Owned Box b=new Box(1); pair(b,b);", "JB003"},
            new String[]{"@Owned Box b=new Box(1); @Borrowed Box r=b; edit(r);", "JB005"},
            new String[]{"@Owned Box b=new Box(1); @Borrowed Box r=b; consume(r);", "JB004"},
            new String[]{"@Owned Box b=new Box(1); Object a=(Object)b;", "JB004"},
            new String[]{"@Owned Box b=new Box(1); @Borrowed Box r=b; r.value++;", "JB005"},
            new String[]{"@Owned Box b=new Box(1); @Borrowed Box r=b; b=new Box(2);", "JB002"},
            new String[]{"@Shared Box b=new Box(1);", "JB011"},
            new String[]{"@Owned Box b=new Box(1); b.toString();", "JB007"},
            new String[]{"@Owned Box b=new Box(1); @Borrowed Box r=b; @Borrowed Box s=r;", "JB010"},
            new String[]{"@Owned Box b=new Box(1); java.util.concurrent.Callable<Integer> c=()->b.value();", "JB006"}
        );
    }
    @ParameterizedTest @MethodSource("invalidBodies") void rejectsViolations(String body, String code) throws Exception {
        var result = compile(method(body), ""); assertFalse(result.success, body);
        assertTrue(result.messages().contains(code), result.messages());
    }
    static Stream<String> invalidDeclarations() {
        return Stream.of(
            "static Box leak(@Borrowed Box b) { return b; }",
            "static int take(@Consumes Box b){return 1;} static void test(){@Owned Box b=new Box(1);b.set(take(b));}",
            "static void hold(@Borrowed Box b,int n){} static int mutate(@MutableBorrow Box b){b.set(1);return 1;} static void test(){@Owned Box b=new Box(1);hold(b,mutate(b));}",
            "static native void escape(@Borrowed Box b); static void test(){@Owned Box b=new Box(1);escape(b);}",
            "static void bad(@Borrowed @Consumes Box b) {}",
            "static void bad(@Scoped Box b) {}",
            "static java.util.List<@Owned Box> bad(){return null;}",
            "static final class Bad {int n; @ReadOnly @Mutating int get(){return n;}}",
            "static void leak(@Borrowed Box b) { stored=b; }",
            "static final class Leaky { static Leaky alias; Leaky(){alias=this;} } static void test(){@Owned Leaky b=new Leaky();}",
            "static final class Nested { Box nested; } static void test(){@Owned Nested b=new Nested();}",
            "static final class Generic<T> { T nested; } static void test(){@Owned Generic<Box> b=new Generic<>();}",
            "static final class Bad {int n; @ReadOnly int get(){return ++n;}}",
            "static final class Bad {int n; @ReadOnly void get(){System.gc();}}",
            "@Immutable static final class Bad { int value; }",
            "@Owned Box field;",
            "interface I {void read(@Borrowed Box b);} static final class Bad implements I { public void read(Box b){} }",
            "static Box factory(){return new Box(1);} static void test(){@Owned Box b=factory();}",
            "static final class Bad {static Bad alias; {alias=this;} } static void test(){@Owned Bad b=new Bad();}",
            "static final class Bad {int n; @Mutating void set(){ Object alias=this; }}",
            "static final class Bad {int n; Bad(){this(1);} Bad(int x){n=x;}} static void test(){@Owned Bad b=new Bad();}",
            "static final class Bad {int n; @ReadOnly Bad self(){return this;}}"
        );
    }
    @ParameterizedTest @MethodSource("invalidDeclarations") void rejectsBadContracts(String declaration) throws Exception {
        var result=compile(PREFIX+declaration+"}", "");
        assertFalse(result.success, declaration); assertTrue(result.messages().contains("JB0"), result.messages());
    }
    @Test void warningAndCompatibilityModesAreExplicit() throws Exception {
        for (String mode : List.of("WARN", "COMPATIBILITY")) {
            var result=compile(method("@Owned Box b=new Box(1); Box a=b;"), " mode="+mode);
            assertTrue(result.success, result.messages());
            assertTrue(result.diagnostics.stream().anyMatch(d->d.getKind()==Diagnostic.Kind.WARNING));
        }
    }
    @Test void reportsJsonWithSourceLocation() throws Exception {
        Path report=output.resolve("diagnostics.json");
        var result=compile(method("@Owned Box b=new Box(1); Box a=b;"), " report="+report);
        assertFalse(result.success);
        String json=Files.readString(report);
        assertTrue(json.contains("\"code\":\"JB004\""));
        assertTrue(json.contains("\"line\":")); assertTrue(json.contains("\"schemaVersion\":1"));
    }
    @Test void annotationsAloneDoNotEnforceAnything() throws Exception {
        var compiler=ToolProvider.getSystemJavaCompiler();
        Path source=output.resolve("Sample.java");
        Files.writeString(source, method("@Owned Box b=new Box(1); Box a=b;"));
        assertEquals(0, compiler.run(null,null,null,"--release","21","-classpath",System.getProperty("java.class.path"),"-d",output.toString(),source.toString()));
    }
    @Test void plainJavacMustFindPlugin() throws Exception {
        var result=compile(method("@Owned Box b=new Box(1);"), "");
        assertTrue(result.success, result.messages());
    }
}
