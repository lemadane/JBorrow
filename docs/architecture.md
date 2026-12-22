# Architecture

| Module | Responsibility |
|---|---|
| jborrow-annotations | CLASS-retained API metadata; no dependencies |
| jborrow-core | Identity-preserving move and LIFO AutoCloseable cleanup |
| jborrow-compiler | ServiceLoader javac plugin; diagnostics and symbol-based lexical analysis |
| jborrow-runtime | Optional thread-confined storage and restricted borrow handles |
| jborrow-gradle | Explicit activation, processor paths, configuration and reports |
| jborrow-maven | Executable Maven consumer fixture using standard compiler-plugin integration |
| jborrow-examples | Strict-checked ownership application and Spring interoperability test |
| jborrow-benchmarks | JMH comparisons and compilation measurements; separate unverified resource adapter |

`JBorrowPlugin` attaches a `TaskListener` to `JavacTask`. At ANALYZE completion, it traverses attributed type trees. `Trees`, `Elements`, and `Types` resolve symbols and types. The listener deduplicates analyzed types; diagnostics deduplicate by source URI, offset and error code. At COMPILATION completion it writes an optional JSON report, including failures.

`BorrowChecker` maps `Element` identities to immutable binding records. Each record contains an ownership root, reference kind, and availability state. Borrow kind and identity remain separate from availability; simultaneous borrow counts are derived from live references with the same root rather than collapsing multiple readers into a single flag. Blocks remove bindings declared inside them. Branches clone and merge environments. Loop heads repeatedly join the entry and back-edge environments, conservatively invalidating differing bindings. A bounded convergence check rejects instead of accepting unknown state.

The exported `OwnershipState` vocabulary includes owned, immutable borrow, mutable borrow, moved, invalid, and unknown. The current engine represents borrow kinds separately and uses OWNED/MOVED/INVALID/UNKNOWN for availability. The enum is not a claim that a full CFG exists. Switch/exception/labeled edges involving tracked values are currently rejected. This keeps unsupported paths from acquiring a safety guarantee. Future non-lexical lifetimes require explicit CFG nodes, liveness, and region constraints; they should replace lexical environment lifetime logic, not annotation APIs.

Receiver effects use a separate structural traversal: scalar field writes are permitted only for mutating methods/constructors, unknown calls and escaping receiver values fail, and method names grant nothing. Type confinement rejects mutable graphs and extensible receiver state. Method-call parameter checks preserve borrows through the full argument list to catch aliasing and nested argument conflicts.

`Diagnostics` emits stable codes using `Trees.printMessage`, preserving javac source locations. JSON schema version 1 records mode, code, severity, file, line, column, and message. JSON is diagnostic output, not a verification certificate. Successful compilation under WARN/COMPATIBILITY must never be treated as a proof.

Future JOpt integration should consume a versioned, per-method verification artifact containing source hashes, mode, assumptions, verified regions, and supported effects. No optimizer currently consumes the diagnostic JSON. Any future optimizer must invalidate evidence when source/contracts change and require STRICT verification. Concur integration should be an optional external contract adapter, never an automatic rewrite to asynchronous execution.

References: [public javac Plugin API](https://docs.oracle.com/en/java/javase/21/docs/api/jdk.compiler/com/sun/source/util/Plugin.html), [JavacTask](https://docs.oracle.com/en/java/javase/21/docs/api/jdk.compiler/com/sun/source/util/JavacTask.html), [Gradle plugin development](https://docs.gradle.org/9.2.1/userguide/java_gradle_plugin.html).
