#!/usr/bin/env python3
"""Render measured JMH JSON without extrapolating missing results."""
import json
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
DOCS=ROOT/'docs'
latency=json.loads((DOCS/'benchmark-runtime.json').read_text())
throughput={x['benchmark']:x for x in json.loads((DOCS/'benchmark-throughput.json').read_text())}
final_buffer=json.loads((DOCS/'benchmark-buffer-final.json').read_text())
for measured in final_buffer:
    if measured['mode']=='thrpt':
        throughput[measured['benchmark']]=measured
    elif measured['mode']=='avgt':
        latency=[measured if item['benchmark']==measured['benchmark'] else item for item in latency]
compilation=json.loads((DOCS/'benchmark-compilation.json').read_text())
environment=json.loads((DOCS/'benchmark-environment.json').read_text())
cpu=next((line.split(':',1)[1].strip() for line in environment['cpu'].splitlines() if line.startswith('Model name:')),'See environment JSON')
text=f'''# Benchmark methodology and measured results

These are actual local JMH 1.37 results from 2026-12-22, using Amazon Corretto 25.0.2, Gradle 9.2.1, Linux x86-64, and **{cpu}**. The environment is a shared development host, without CPU pinning, frequency control, or host isolation. Source is compiled for Java 21. This is a reproducible small-workload measurement, not an enterprise performance claim.

Each recorded run used **two JVM forks**, **two 500 ms warmup iterations**, and **three 500 ms measurement iterations per fork**, one benchmark thread, and `-prof gc`. Latency and throughput were measured separately. The runtime-buffer row uses a final remeasurement with the same settings after adding reader-counter overflow protection; the original aggregate measurements are retained. Errors below are JMH's reported 99.9% confidence errors; raw files retain fork/iteration samples and profiler details. Short warmups and broad errors limit conclusions. No tests or consumer builds ran concurrently with measured iterations during this run.

## Four-byte payload and cleanup workloads

Payload workloads construct private data representing four equal bytes and return their sum. Conventional sharing passes a fresh scalar object to a reader; defensive copying makes another scalar object first; compile-time verification constructs an owned object and reads it through an annotated lexical borrow. The benchmark source itself compiles with `-Xplugin:JBorrow`. Runtime verification uses restricted byte-buffer storage, writes the same four byte values under an exclusive handle, then reads their sum under a shared handle. Different storage representation and setup costs mean this is an end-to-end API comparison, not an isolated measurement of borrow-counter overhead.

The JVM can scalar-replace objects and remove copies. The first three workloads measured approximately zero bytes allocated per operation: **this workload demonstrates no allocation-saving advantage for JBorrow**. Sub-nanosecond means mainly reflect optimized arithmetic; small ranking differences are not meaningful.

The resource pair constructs two resources, closes them, and returns the sum of close counts. One uses ordinary try-with-resources; the other registers both in ResourceScope. Both return 2 and close in reverse order. ResourceScope is compiled in an explicitly unverified adapter because static scoped lifetime verification is unsupported. A separate `BorrowBenchmark.tryWithResources` measures only a minimal empty-resource baseline returning 0; it is not compared to that resource pair below, but its raw measurement is retained.

| Benchmark | Mean latency ± error (ns/op) | Throughput (ops/µs) | Allocation (B/op) |
|---|---:|---:|---:|
'''
for item in latency:
    name=item['benchmark']
    if name.endswith('BorrowBenchmark.tryWithResources'):continue
    p=item['primaryMetric']; t=throughput[name]['primaryMetric']; a=item['secondaryMetrics']['gc.alloc.rate.norm']
    short='.'.join(name.split('.')[-2:])
    text+=f"| {short} | {p['score']*1000:.3f} ± {p['scoreError']*1000:.3f} | {t['score']:.3f} | {a['score']:.3f} |\n"
text+='''
The restricted runtime API and scope registry have measurable costs here. No claim is made that they outperform conventional Java. Allocation rate, normalized allocation, collection count and GC time are available in the raw profiler output. Near-zero values include measurement noise. No live-heap footprint, peak RSS, dedicated CPU-time profiler, tail-latency distribution, production application benchmark, or cross-language Rust comparison was measured.

## Compiler benchmark

The same annotated source is compiled through `JavaCompiler` with and without the plugin. Each operation creates/closes a standard file manager and writes class files to a temporary directory. The run includes parsing, attribution, code generation and local file I/O; it does not isolate only AST traversal.

| Verification | Mean ± error (ms/compile) | Allocation (bytes/compile) |
|---|---:|---:|
'''
for item in compilation:
    p=item['primaryMetric'];a=item['secondaryMetrics']['gc.alloc.rate.norm']
    text+=f"| {item['params']['verify']} | {p['score']:.3f} ± {p['scoreError']:.3f} | {a['score']:.0f} |\n"
text+='''
The measured confidence intervals overlap substantially. This run does not establish a statistically reliable compilation-overhead percentage. Larger multi-file source sets, longer warmup/measurement, and an isolated host are needed before drawing general conclusions.

## Reproduce

From the repository root (JDK 21+; use the recorded JDK for comparable numbers):

```sh
./gradlew :jborrow-benchmarks:jmh -PjmhArgs='BorrowBenchmark|ResourceBenchmark -bm avgt -wi 2 -i 3 -w 500ms -r 500ms -f 2 -prof gc -rf json -rff ../docs/benchmark-runtime.json'
./gradlew :jborrow-benchmarks:jmh -PjmhArgs='BorrowBenchmark|ResourceBenchmark -bm thrpt -wi 2 -i 3 -w 500ms -r 500ms -f 2 -prof gc -rf json -rff ../docs/benchmark-throughput.json'
./gradlew :jborrow-benchmarks:jmh -PjmhArgs='CompilerBenchmark -wi 2 -i 3 -w 500ms -r 500ms -f 2 -prof gc -rf json -rff ../docs/benchmark-compilation.json'
./gradlew :jborrow-benchmarks:jmh -PjmhArgs='BorrowBenchmark.runtimeVerified -bm avgt,thrpt -wi 2 -i 3 -w 500ms -r 500ms -f 2 -prof gc -rf json -rff ../docs/benchmark-buffer-final.json'
python3 scripts/summarize-benchmarks.py
```

For a longer run use the task defaults: three 1 s warmups, five 1 s measurements and two forks, or increase these further. Keep comparisons on the same JDK/host and disclose environmental changes. Do not interpret diagnostic success as an optimization transformation.

Raw evidence: [latency/GC](benchmark-runtime.json), [throughput/GC](benchmark-throughput.json), [compilation/GC](benchmark-compilation.json), [final buffer measurement](benchmark-buffer-final.json), [environment](benchmark-environment.json). Methodology follows the [OpenJDK JMH project](https://github.com/openjdk/jmh); use JMH's profilers and samples when extending workloads.
'''
(DOCS/'benchmarks.md').write_text(text)
