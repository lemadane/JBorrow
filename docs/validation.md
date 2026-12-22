# Implementation and validation report

The initial workspace contained no project files or Git repository. No existing project work was overwritten. This implementation creates the requested eight-module Gradle layout, wrapper, Apache-2.0 license, code, tests, examples, integration fixtures, benchmarks, documentation, and CI/release preparation.

The checker is experimental and deliberately narrower than the full proposed production system. The [capability matrix](status.md) is the authoritative boundary between implemented behavior, conservative rejection, and remaining work. No remote publication, release, or credential use occurred.

## Executed verification

- `./gradlew clean build`: compiled Java 21 bytecode, built JARs/sources/Javadocs, ran automated tests and validated the Gradle plugin descriptor.
- Builds and tests on Amazon Corretto 21.0.9 and 25.0.2 using Gradle Wrapper 9.2.1. Final suite: **101 tests, zero failures, zero errors, zero skips**.
- `./gradlew :jborrow-examples:run`: strict compilation followed by output `Lemuel`, `Mel`, `42`.
- `./gradlew publishAllPublicationsToLocalValidationRepository`: generated local Maven publications and Gradle plugin markers under `build/repository`.
- `python3 scripts/verify-integrations.py`: isolated Gradle/Maven/CLI consumers accepted valid code and rejected aliasing. Gradle main and test sources were checked, JSON was parsed, and explicit disable behavior was exercised. javac with the compiler artifact removed failed with “plug-in not found”. These checks ran on JDK 25, with the expanded consumer checks also run on JDK 21.
- Spring Boot 4.2.1 started an actual application context and invoked a service whose local ownership body was compiled in STRICT mode.
- JMH executed forked latency, throughput, compilation, and GC/allocation benchmarks. [Methodology and raw evidence](benchmarks.md).

## Automated coverage

Compiler tests use `JavaCompiler`, real plugin ServiceLoader discovery, temporary class output, positive compilation assertions, and stable-code negative assertions. Cases include lexical readers/writers, fresh construction, moves, reassignment, branch joins, loop convergence, early returns, native contract rejection, override mismatch, generic/nested-field rejection, arrays, casts, callbacks, virtual threads, futures, ordinary Java interoperability, effect-contract lies, constructor leakage, aliasing through call arguments, receiver consumption during argument evaluation, and reference-valued assignment leakage.

Core tests check identity-preserving move, LIFO cleanup, suppression nesting, repeated exception objects, cleanup after Error or unusual Throwable, duplicate registration, and idempotent close. Runtime tests check input-array isolation, multiple readers, writer exclusion, moved owners, closed handles, and both platform/virtual-thread access rejection.

Integration scripts are black-box acceptance tests in addition to the JUnit count. Dependency review, CodeQL, and Dependabot are configured for CI but have **not** been executed remotely; no independent vulnerability audit or safety certification is claimed. Remote Central/Packages/Portal/JitPack publication has not been tested.

## Remaining limitations

Tracked exception/switch/labeled control flow, mutable object graphs, generic containers, reborrowing, binary-only contracts, dynamic ownership dispatch, and scoped resource lifetime proofs are conservatively rejected. The cleanup API itself works in an unverified adapter, but enabling it does not make resources non-escaping. Generic callback-based runtime owners, SARIF, non-lexical lifetimes, optimization metadata export, and concurrency transfer remain future work.

Compilation success in WARN or COMPATIBILITY is not proof. Unverified callers, reflection, native code and modified bytecode remain outside the verifier's guarantees. The repository is a tested foundation for further development, not a completed Rust-equivalent Java safety system.

## Final JUnit results

| Module | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| jborrow-compiler | 88 | 0 | 0 | 0 |
| jborrow-core | 7 | 0 | 0 | 0 |
| jborrow-examples | 1 | 0 | 0 | 0 |
| jborrow-runtime | 5 | 0 | 0 | 0 |
