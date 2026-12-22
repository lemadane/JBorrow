# Implementation status and roadmap

This is a working experimental implementation, not a claim that the entire requested production roadmap is complete. Correctness is prioritized by rejecting unsupported tracked constructs. An independent soundness audit is still needed before production safety claims.

| Capability | Current evidence / behavior |
|---|---|
| Annotation API, Java 21, no preview features | Implemented; core modules dependency-free at runtime |
| Plugin activation | ServiceLoader; black-box javac, Gradle and Maven tests, including missing-plugin failure |
| Local ownership and alias prevention | Positive and negative JavaCompiler tests; only confined final source types |
| Immutable/exclusive lexical borrowing | Multiple readers, writer exclusion, owner access conflicts and block release tested |
| Moves and reassignment | Zero-copy identity test; use-after-move, borrow-after-move, conflicting move and reassignment tests |
| Receiver effects | Structural scalar-only verification; lying @ReadOnly contracts and constructor escape rejected |
| Parameter borrowing/consumption | Source-visible static/final contracts; call-site aliases and nested-argument conflicts tested |
| Branches and loops | Conservative flow merges; finite loop-head convergence; early-return and repeated-move tests |
| Switch, try/catch/finally, tracked TWR, labeled exits | Explicit JB010 rejection when tracked bindings are involved; ordinary Java remains usable |
| Nested fields, arrays, generic containers | Mutable tracked graphs rejected; aliases through array initializers, generic external calls and casts tested |
| Inheritance and interfaces | Contract changes rejected; ownership-bearing dynamic dispatch rejected; polymorphic proof deferred |
| Concurrency/callbacks | Tracked captures rejected for lambdas, method references, anonymous classes, virtual threads/futures; immutable snapshots allowed |
| Deterministic cleanup | LIFO, exception suppression, error cleanup, duplicate registration and idempotence tested |
| Scoped resource lifetime proof | Not implemented; STRICT rejects scope/own and @Scoped contracts |
| Runtime verification | Restricted OwnedBuffer views; conflict, moved/closed state, alias isolation and thread checks tested |
| Generic runtime Owned<T> callbacks | Not implemented: raw callbacks can mutate or leak values |
| Diagnostics and modes | Stable codes and source locations; STRICT/WARN/COMPATIBILITY and JSON tested; SARIF deferred |
| External API contracts | Tiny documented String/Object allowlist; general external trust registry deferred |
| Spring Boot | Actual Boot 4.2.1 application-context test with strict-checked local value; proxy ownership unsupported |
| Benchmarks | Actual JMH latency, throughput, GC/allocation and compilation measurements; no universal speedup claim |
| Publication | Sources/Javadoc/POM/signing/release preparation and local consumer validation; no remote release performed |
| Optimization integration | JOpt evidence format design documented; no optimization transformations or exported proof certificate |

## Remaining work

1. Audit the current subset independently and grow adversarial cross-file/separately-compiled tests before broadening accepted syntax.
2. Replace conservative rejection of exception/switch edges with an explicit CFG, exceptional successors, and a tested lifetime lattice.
3. Verify scoped resource registration and escape through cleanup callbacks; add proof-preserving generic factories.
4. Extend effect summaries, immutable graph proof, external contract manifests, and safe polymorphic dispatch.
5. Add verified callback bodies or generated restricted object views before introducing a general-purpose runtime owner.
6. Add non-lexical lifetimes, safe concurrency transfer, SARIF, versioned optimization evidence, and optional Concur integration.
7. Perform isolated-host application benchmarks, dependency/security audits, cross-JDK compatibility review, and publication onboarding.
