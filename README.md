# JBorrow

**Own safely. Borrow confidently. Build efficiently.**

JBorrow is an experimental Java 21+ library and `javac` plugin for explicit ownership and lexical borrowing. It checks a deliberately narrow, conservative subset of Java. It does not provide Rust-equivalent whole-program memory safety and is not yet production-certified.

Use it to make local aliasing rules explicit, catch use after transfer, and identify places where defensive copies might be avoidable. The verifier does not optimize bytecode, reduce heap usage automatically, eliminate garbage collection, or destroy ordinary heap objects.

## Build and try

A full JDK 21 or newer is required; no preview features or JVM changes are used. Gradle Wrapper 9.2.1 builds Java 21 bytecode. Core, annotations, compiler, and runtime have no mandatory third-party runtime dependencies.

```sh
./gradlew clean build
./gradlew :jborrow-examples:run
./gradlew publishAllPublicationsToLocalValidationRepository
python3 scripts/verify-integrations.py  # also requires Maven and javac on PATH
```

Artifacts are not published remotely. The last command checks real consumer builds, including negative compilation and missing-plugin failure. See [validation](docs/validation.md) and [implementation status](docs/status.md).

## Ownership and borrowing

An owner is the one verified binding authorized to create borrows or transfer a value. Plain assignment of that binding to another reference is rejected. Multiple read-only borrows may coexist; a mutable borrow excludes all other access, including owner reads. A borrow ends at the closing brace of its declaring block, not at its last use.

```java
import io.github.lemadane.jborrow.JBorrow;
import io.github.lemadane.jborrow.annotations.*;

public final class Example {
    static final class User {
        private String name;
        User(String name) { this.name = name; }
        @ReadOnly String name() { return name; }
        @Mutating void rename(String name) { this.name = name; }
    }

    static void run() {
        @Owned User user = new User("Lemuel");
        {
            @Borrowed User reader = user;
            System.out.println(reader.name());
            // user.rename("Mel"); // JB002: active reader
        }
        {
            @MutableBorrow User editor = user;
            editor.rename("Mel");
            // user.name(); // JB003: active writer
        }
        @Owned User next = JBorrow.move(user);
        // user.name(); // JB001: moved
        user = new User("New owner");
    }
}
```

`move` returns the identical JVM reference. It does not copy, clone, or allocate. Invalidation is a compiler rule; the old physical reference may still exist. Annotations and `move` alone enforce nothing.

Owned types currently must be source-visible final top-level or static nested classes, extend only `Object`, and contain only primitive or `String` instance fields. Constructors and receiver effects are checked structurally. No getter-name heuristic is used. Reference graphs, arrays as tracked values, factories, binary-only constructors, reborrows, and polymorphic ownership calls are rejected.

```java
static void display(@Borrowed User user) {
    System.out.println(user.name());
}
static void update(@MutableBorrow User user) {
    user.rename("Mel");
}
static void consume(@Consumes User user) {
    user.rename("Consumed");
}
```

Callers must pass tracked references. An external caller compiled without the plugin can violate these contracts; verified boundaries are not a JVM sandbox. Interface overrides must preserve contracts, but dynamic ownership dispatch is currently rejected. [Full rules and annotation targets](docs/semantics.md).

## Gradle integration

For local use, first publish to `build/repository` as shown above. Add that absolute repository URL to `pluginManagement.repositories` in the consumer's `settings.gradle` and to the project's repositories. For an eventual public release, use the released version and its published repository instead. Version `0.1.0-SNAPSHOT` is currently local only.

```groovy
plugins {
    id 'java'
    id 'io.github.lemadane.jborrow' version '0.1.0-SNAPSHOT'
}
repositories {
    maven { url = uri('/absolute/path/to/JBorrow/build/repository') }
    mavenCentral()
}
jborrow {
    enabled = true
    mode = 'STRICT'
    runtimeChecks = false
    report = true
}
dependencies {
    implementation 'io.github.lemadane:jborrow-core:0.1.0-SNAPSHOT'
}
```

The plugin adds annotations and compiler processor paths and explicitly passes `-Xplugin:JBorrow`. Missing artifacts or activation fail compilation. It disables incremental Java compilation because method contracts require the complete source set. `runtimeChecks=true` adds the optional runtime library; it does **not** instrument ordinary Java code. JSON reports are written per compile task under `build/reports/jborrow`. Report paths containing whitespace are rejected explicitly; disable reports or use another project path.

## Maven and command-line integration

Use standard `maven-compiler-plugin` configuration; no extra Maven extension is required. The runnable [Maven fixture](jborrow-maven/pom.xml) includes dependencies and the local repository.

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-compiler-plugin</artifactId>
  <version>3.14.1</version>
  <configuration>
    <release>21</release>
    <fork>true</fork>
    <annotationProcessorPaths>
      <path>
        <groupId>io.github.lemadane</groupId>
        <artifactId>jborrow-compiler</artifactId>
        <version>0.1.0-SNAPSHOT</version>
      </path>
    </annotationProcessorPaths>
    <compilerArgs><arg>-Xplugin:JBorrow mode=STRICT</arg></compilerArgs>
  </configuration>
</plugin>
```

Add `jborrow-core` as a dependency when using `move` or cleanup; `jborrow-annotations` alone is enough for annotation-only consumers. On the CLI, put the compiler JAR and its annotation dependency on the processor path (or classpath when no processor path is supplied):

```sh
CP="jborrow-annotations/build/libs/jborrow-annotations-0.1.0-SNAPSHOT.jar:jborrow-core/build/libs/jborrow-core-0.1.0-SNAPSHOT.jar:jborrow-compiler/build/libs/jborrow-compiler-0.1.0-SNAPSHOT.jar"
javac --release 21 -cp "$CP" '-Xplugin:JBorrow mode=STRICT report=build/jborrow.json' Example.java
```

Use `;` as the classpath separator on Windows. The entire plugin option with its arguments is one compiler argument. Options are `mode=STRICT|WARN|COMPATIBILITY` and `report=path.json`. Unknown options fail activation. STRICT emits errors; WARN emits warnings; COMPATIBILITY emits warnings explicitly identifying missing guarantees. Neither warning mode establishes safety for diagnosed code. [Diagnostic codes](docs/diagnostics.md).

## Concurrency and Spring Boot

Tracked captures in lambdas, method references, local/anonymous classes, virtual threads, executors, and futures are rejected without guessing whether a callback runs immediately. Pass an immutable scalar snapshot instead:

```java
@Owned User user = new User("Lemuel");
String name = user.name();
Thread.startVirtualThread(() -> System.out.println(name));
```

Virtual threads do not make shared mutable objects safe. Runtime handles are thread-confined, including after `move`. There is no ownership-transfer-to-another-thread API yet.

Keep Spring-managed beans, proxies, and entities outside the owned region. In a service method, construct a final local value, verify its borrowing, and return scalar/immutable results. Do not annotate an injected singleton as `@Owned`. The [Spring Boot fixture](jborrow-examples/src/test/java/io/github/lemadane/jborrow/examples/SpringBootTest.java) boots an actual application context and calls a service using a local verified value. This demonstrates conventional interoperability, not Spring proxy ownership verification.

## Deterministic cleanup

```java
JBorrow.scope(scope -> {
    var resource = scope.own(openResource());
    resource.process();
});
```

`ResourceScope` closes `AutoCloseable` resources in reverse acquisition order, including on errors. Body exceptions remain primary; close failures are suppressed with the same nesting as an enclosing try-with-resources scope. Duplicate registration and cross-thread access are rejected. `close()` is idempotent.

**Cleanup works, but static resource escape verification is not implemented.** In STRICT mode the checker rejects `scope`/`own` calls with JB010. Use this API only in a deliberately unverified adapter or a warning mode, without claiming verified lifetimes. Ordinary try-with-resources remains appropriate for resources outside tracked regions. No finalizers, `System.gc`, or unsafe memory operations are used.

## Optional runtime verification

The runtime API deliberately uses restricted views instead of giving arbitrary callbacks access to a mutable object:

```java
import io.github.lemadane.jborrow.runtime.OwnedBuffer;

var owner = OwnedBuffer.copyOf(new byte[] {1, 2, 3});
try (var reader = owner.borrow()) {
    System.out.println(reader.get(0));
}
try (var editor = owner.borrowMut()) {
    editor.set(0, (byte)7);
}
var next = owner.move();
```

`copyOf` copies once to prevent input aliases; `allocate` creates fresh storage; `move` transfers storage without copying. Handles expose only scalar operations and never return arrays. Conflicting borrows, closed handles, moved owners, and use by another thread throw `IllegalStateException`.

A general-purpose `Owned<T>.read(Function<T,R>)` would permit mutation and escape through the callback. It is intentionally **not implemented** until callback verification or generated restricted views exist. Reflection/native code can bypass library encapsulation.

## Architecture, measurements, and limits

The [architecture](docs/architecture.md) separates annotation metadata, zero-copy/cleanup APIs, a public-javac-API checker, optional runtime checks, and build integration. No `--add-exports`, JVM agent, unsupported compiler internals, JOpt, or Concur dependency is used.

[JMH methodology and measured results](docs/benchmarks.md) include latency, throughput, allocation/GC metrics, and compilation cost. The benchmark is a small reproducible workload, not evidence of universal memory savings. The JVM can eliminate defensive copies independently of JBorrow.

Important limits: lexical lifetimes; scalar object state only; no arbitrary external contract trust; conservative loop merges; tracked switch/exception/labeled control flow rejected; no nested ownership graphs, generic tracked containers, static resource lifetimes, SARIF, or whole-program proof. Reflection, native code, separately compiled callers, and disabled/warning verification are trust boundaries. This release should undergo independent soundness review before safety-critical use.

[Roadmap and capability matrix](docs/status.md) distinguish tested behavior from rejected constructs and future work. [Contributing](CONTRIBUTING.md), [release preparation](docs/releasing.md), [changelog](CHANGELOG.md). Apache License 2.0.
