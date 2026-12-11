# Spike: SC9-D protocol and update experiments

Disposable, isolated experiments for the
[SC9-D discovery](../../docs/discovery/unified-server-administration-and-updates.md)
(2026-12-11). Not part of the Gradle build, not shipped, not run by CI.
**Correctness only: no timing is measured or printed** (benchmark
campaigns are suspended, see the
[benchmark policy](../../docs/benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10)).
JDK only; production code is used unchanged and nothing is modified.

| Experiment | Question |
| --- | --- |
| E1 | Does V1 negotiation pick the highest common protocol version? |
| E2 | Can a V1 `WELCOME` offer one capability under two schemas? |
| E3 | What does a schema-1 client do with a schema-2 grant? |
| E4 | How does the V1 decoder treat future clientbound frame codes? |
| E5 | Does a V2-capable `HELLO` still negotiate with a V1 server? |
| E6 | Can the JDK alone sign and verify an update manifest (Ed25519)? |
| E7 | Is SHA-256 available without a dependency? |

## Running

```sh
./gradlew :libs:protocol:jar
java -cp libs/protocol/build/libs/unified-protocol-0.1.0-SNAPSHOT.jar \
  spikes/sc9d-protocol-updates/Sc9dExperiments.java
```

## Output (2026-12-11, protocol built from `6263c86`)

```text
E1 choose [1,2]x[1,1]=1 [1,2]x[1,2]=2 [2,3]x[1,1]=0 [1,1]x[1,3]=1
E2 duplicate-id WELCOME: rejected (DUPLICATE)
E3 schema-2 grant: session=READY trial=true shulker=false welcomeBytes=73
E4 0x20: rejected UNKNOWN_TYPE
E4 0x30: rejected UNKNOWN_TYPE
E4 0x31: rejected UNKNOWN_TYPE
E5 HELLO(1,2) bytes=3 v1-server answer=WELCOME
E6 sig=64B pub=44B valid=true tampered=false otherKey=false
E7 sha256 len=32
```

Keys in E6 are generated per run and never stored.
