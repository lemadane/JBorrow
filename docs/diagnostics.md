# Diagnostics

| Code | Meaning | Typical correction |
|---|---|---|
| JB001 | Moved or possibly moved binding accessed | Reassign a fresh owner, or avoid the move on a reaching path |
| JB002 | Mutation/transfer conflicts with a reader | End the reader's lexical block |
| JB003 | Exclusive borrow/argument alias conflict | End the writer or pass distinct owners |
| JB004 | Reference escape, raw alias, nested alias or transfer of a borrow | Return scalar snapshots or declare a parameter borrow |
| JB005 | Mutation through a reader | Request an exclusive mutable borrow |
| JB006 | Tracked reference captured | Capture an immutable scalar snapshot |
| JB007 | Unverified constructor, method, receiver effect, or boundary | Use a source-visible confined constructor or verified static/final contract |
| JB008 | Invalid ownership initialization or move destination | Use fresh construction or initialize an owned binding with move |
| JB009 | Contract conflict, invalid effect or override mismatch | Preserve and implement the declared contract |
| JB010 | Unsupported construct or lifetime proof | Isolate a smaller supported verified method |
| JB011 | Invalid immutable/shared type | Use final scalar/String data |

STRICT errors prevent javac success. WARN and COMPATIBILITY retain diagnostic locations but allow compilation; the latter labels the unavailable guarantee. There is no suppression that silently certifies an unsafe construct.

```json
{"schemaVersion":1,"mode":"STRICT","diagnostics":[{"code":"JB004","severity":"ERROR","file":"file:///src/Example.java","line":12,"column":20,"message":"Raw tracked reference may escape or create an alias. Use a borrow contract, scalar member access, or move."}]}
```

Report-writing failures fail compilation rather than silently losing CI evidence. SARIF is not implemented. Diagnostics may conservatively report more than one issue at a location.
