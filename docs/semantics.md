# Annotation and interoperability semantics

All annotations use CLASS retention. They have no runtime enforcement by themselves. Package: `io.github.lemadane.jborrow.annotations`. Reference annotations are recognized by fully qualified compiler symbols, including type-use metadata, never by a source-name substring.

| Annotation | Java targets | Enforced meaning and restrictions |
|---|---|---|
| `@Owned` | type use, local, parameter, field | Exclusive local binding. Parameter means ownership-taking contract. Fields and annotated return types rejected. Only fresh verified construction or built-in move initializes a local. |
| `@Borrowed` | type use, local, parameter | Read-only lexical borrow. Multiple readers permitted; receiver mutation, escape, and transfer forbidden. |
| `@MutableBorrow` | type use, local, parameter | Exclusive lexical borrow. Conflicting owner/borrow access rejected. Reborrowing rejected. |
| `@Move` | method | Reserved transfer marker. User-defined intrinsics rejected. Only the symbol `JBorrow.move` has transfer semantics. |
| `@NoEscape` | constructor, method, parameter | Assertion to verify, not a trust bypass. Reference parameters require a borrow contract. Unsupported bodies fail. |
| `@Scoped` | type use, local, parameter | Reserved scoped-reference contract. Static lifetime proof is unsupported and rejected. |
| `@ReadOnly` | method | Receiver effect must be scalar/String-only and not mutate fields, escape this, invoke unknown code, or return mutable references. No getter-name assumption. |
| `@Mutating` | method | Permits scalar receiver writes; still forbids escape or unknown effects. |
| `@Consumes` | parameter | Argument ownership transfers on invocation; caller binding is moved. Borrowed arguments cannot satisfy it. |
| `@Shared` | type use, local, parameter | Only primitive/String or structurally verified `@Immutable` data permitted. Does not certify unrelated static state or arbitrary method effects. |
| `@Immutable` | type | Final source-visible class, final primitive/String instance fields, no inherited state or instance initializer blocks. Mutable statics are outside the data-immutability claim. |

Type-use syntax is broader than the supported semantic subset. Nested ownership annotations in arrays/type arguments, wildcards, return types, casts, and other unsupported positions must not be used to imply verified ownership. Unsupported nested reference types are rejected when used as tracked bindings. See the status matrix for limits.

Borrow identities are distinct bindings sharing an ownership root. An owner cannot be reassigned while borrowed. Borrow bindings cannot be reassigned. Borrow lifetimes end lexically; block exit does not deterministically free memory. The owner may be rebound to a fresh value after transfer. Conditional merges retain availability only when every reaching path agrees. Loops iterate the finite conservative lattice to convergence; states that differ become invalid. Loop early exits can cause conservative rejections.

Calls carrying tracked references require source-visible static/private/final methods or methods of final classes. Parameters must declare borrowing or consumption. Method bodies are checked in the same compilation, and overrides must preserve exact contracts. There is no binary annotation trust registry yet. Normal generic Java code is unaffected, but tracked generic containers/abstract type variables fail the confined-type check. Scalar-only generic classes can be verified if they have no reference-valued instance fields.

Borrowed references cannot be assigned to ordinary locals, returned, stored in fields/arrays/collections, cast to leak an alias, passed to unknown methods/constructors, or captured. Scalar results may cross ordinary Java boundaries. Access to nested mutable values is rejected by the type restriction rather than assuming they are immutable.

The only trusted receiver-effect calls are a small allowlist on JDK `String`: `length`, `isEmpty`, `charAt`, `equals`, `hashCode`, and `substring`, with scalar/String return types. `Object`'s no-argument constructor is trusted. These assumptions are encoded explicitly in the checker. No user annotation grants external trust.

A source-visible contract is not a global Java proof. A separately compiled caller can retain aliases, reflection can change private state, and native code or bytecode modification can violate assumptions. Compile complete verified source sets with STRICT mode. Unverified applications can consume the annotations but receive no ownership guarantees.
