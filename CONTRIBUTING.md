# Contributing

Use JDK 21+ and the committed Gradle Wrapper. Run `./gradlew clean build`, then local publication and `python3 scripts/verify-integrations.py`. Run the suite on JDK 21 and a newer compatible JDK. Tests use JavaCompiler to assert both success and failure; negative cases must assert a stable diagnostic code, not only any syntax error.

For checker changes, add an adversarial counterexample and a positive example. Prefer rejection to unproved acceptance. Never grant trust based on method names or arbitrary binary annotations. Keep compiler internals out of the implementation. Document accepted constructs, rejected constructs, assumptions, and observed results separately.

Runtime APIs must preserve exception semantics, thread confinement, and alias isolation. Do not add a raw-reference callback API without a complete enforcement story. Use JMH for performance claims; commit raw results and environment details, and report inconclusive results honestly. Publishing and remote releases require explicit maintainer authorization.
