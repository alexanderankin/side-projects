# MLS group messaging sample

This Java 25 library uses Bouncy Castle 1.87 for MLS framing, TreeKEM, HPKE, the epoch key schedule, and the Secret Tree. The sample compares RFC 9420's X25519/Ed25519 suite, ML-KEM-768 with ML-DSA-65, and hybrid ML-KEM-768 + X25519 with ML-DSA-44. The two PQ suites use Bouncy Castle's experimental wire IDs. [RFC 9420](https://www.rfc-editor.org/rfc/rfc9420.html) · [IETF PQ MLS draft](https://datatracker.ietf.org/doc/draft-ietf-mls-pq-ciphersuites/) · [Bouncy Castle specifications](https://github.com/bcgit/bc-java/blob/main/docs/specifications.md)

From the repository root, run both suites with the existing Gradle conventions.

```sh
./gradlew :misc:scratch:rfcs:rfc-9420-9750:check
```

## Read the tests first

| Test | What to follow |
| --- | --- |
| [PqCryptoTest](src/test/java/side/scratch/mls/PqCryptoTest.java) | ML-KEM gives both peers a shared secret and puts the encapsulation on the wire. HPKE turns that secret into authenticated encryption for Welcome and UpdatePath. ML-DSA signs the relevant structure under its MLS label. [FIPS 203](https://csrc.nist.gov/pubs/fips/203/final) · [FIPS 204](https://csrc.nist.gov/pubs/fips/204/final) |
| [KeyScheduleTest](src/test/java/side/scratch/mls/KeyScheduleTest.java) | The GroupContext binds the tree and transcript into an epoch. The Secret Tree derives each sender's per-generation keys and nonces. [RFC 9420 §§8–9](https://www.rfc-editor.org/rfc/rfc9420.html#section-8) · [MLS working group vector](https://github.com/mlswg/mls-implementations/blob/2034fe72e0c805a683ba76165660c834f2a8142a/test-vectors/crypto-basics.json) |
| [GroupSessionTest](src/test/java/side/scratch/mls/GroupSessionTest.java) | Reject spoofed credentials, tampered commits, changed authenticated data, and replays. Handle skipped application generations within an epoch. |
| [MemberJoinsTest](src/itest/java/side/scratch/mls/MemberJoinsTest.java) | Publish a signed KeyPackage, commit the Add, open the Welcome, then compare epoch authenticators and exchange messages. |
| [MemberOfflineTest](src/itest/java/side/scratch/mls/MemberOfflineTest.java) | An offline client applies queued ciphertexts and commits in order. Two competing commits share one base epoch and delivery picks a winner. |
| [MemberRemovedTest](src/itest/java/side/scratch/mls/MemberRemovedTest.java) and [DeviceReplacementTest](src/itest/java/side/scratch/mls/DeviceReplacementTest.java) | Remove a leaf and rotate the TreeKEM path. Independently enrolled devices get their own group membership and history boundaries. |

## Client and delivery boundary

- [MlsDevice](src/main/java/side/scratch/mls/MlsDevice.java) owns a device signing key. It generates distinct HPKE init and leaf keys for each published KeyPackage. A [JoinRequest](src/main/java/side/scratch/mls/JoinRequest.java) holds the private keys until it accepts a Welcome for the expected group and inviter.
- [GroupSession](src/main/java/side/scratch/mls/GroupSession.java) stages locally generated commits and applies the winning wire message on each member, including its author. Each accepted Commit changes the epoch. The committer's fresh TreeKEM path secret feeds the key schedule, and the confirmation tag checks that continuing members derived the same new state.
- The [authentication port](src/main/java/side/scratch/mls/AuthenticationService.java) resolves trusted device credentials. The [in-memory delivery fixture](src/itest/java/side/scratch/mls/InMemoryMessaging.java) orders opaque MLS messages and queues them by recipient. The delivery side can store public KeyPackages, queued wire bytes, ordering metadata, and delivery cursors. Device signing keys, private KeyPackage material, ratchet state, and message plaintext stay on clients. A real key-package directory atomically reserves one-time packages, and delivery releases the Welcome only after its Commit wins. [RFC 9750 §§4–5](https://www.rfc-editor.org/rfc/rfc9750.html#section-4)

The sample uses basic credentials, public member commits with inline proposals, and one live epoch per device. Offline clients must receive old-epoch messages before the next Commit. The wire exposes authenticated data and public handshake metadata. Durable client state, crash-safe send and receive, cross-implementation PQ interop, and reliable secret erasure remain outside the sample.

This code studies MLS for the group side of a Signal-style application. Signal documents its own asynchronous session establishment and ratcheting in the PQXDH and Double Ratchet specifications. [Signal PQXDH](https://signal.org/docs/specifications/pqxdh/) · [Signal Double Ratchet and Triple Ratchet](https://signal.org/docs/specifications/doubleratchet/)

The local `rfc9750.txt` covers the MLS architecture. The file named `rfc9240.txt` covers ALTO property maps. [MLS protocol text, RFC 9420](https://www.rfc-editor.org/rfc/rfc9420.txt)

## Run the client and relay

From the repo root, build both runnable JARs. Then run the relay and two copies of the CLI in separate terminals.

```sh
./gradlew :misc:scratch:rfcs:rfc-9420-9750:mlsClientShadowJar :misc:scratch:rfcs:rfc-9420-9750:mlsServerShadowJar
java -jar misc/scratch/rfcs/rfc-9420-9750/build/libs/mls-server.jar
java -jar misc/scratch/rfcs/rfc-9420-9750/build/libs/mls-client.jar --device alice
java -jar misc/scratch/rfcs/rfc-9420-9750/build/libs/mls-client.jar --device bob
```

1. Run `key` on each client. Exchange the output through a trusted channel and pin it with `trust DEVICE PUBLIC_KEY`.
2. Alice runs `create` and shares the printed group ID. Bob runs `expect-invite GROUP alice` and `publish-key`.
3. Alice runs `add GROUP bob`. Both run `sync`, then use `send GROUP hello`, `sync`, and `history`. Run `sync` after `add`, `remove`, and `update` to apply the ordered Commit locally. A lost Add can use a fresh KeyPackage from `publish-key --replace`.

Both commands default to memory. Pass `--store PATH` for a POSIX file snapshot, with a separate path per process. The relay persists its queue, epoch order, available and spent KeyPackages, and publication IDs. The client restores its signing identity, pins, delivery cursor for that relay, and plaintext history from an owner-only file. Keep the CLI running to retain its live group and pending Welcome state. After a client restart, an existing member can remove and re-invite that device to establish a fresh session. The HTTP relay listens on loopback and assumes trusted local callers.

For scripts, use `-- COMMAND [ARGS...]` to run one command without reading stdin. Use `--batch` to read one command per line from stdin until EOF or `exit`. Batch mode skips the startup help and exits with the status of the first failing command.

```sh
java -jar build/libs/mls-client.jar --device alice --store alice.json -- key
java -jar build/libs/mls-client.jar --device alice --store alice.json --batch < alice.commands
```

Run these from this module directory. Use one running batch process per device for commands that share a live MLS session, including accepting a Welcome and sending to the joined group.

The [client/relay integration tests](src/itest/java/side/scratch/mlsclient/ClientServerTest.java) exercise real HTTP delivery and a relay restart. The client uses the JDK HTTP client, and Reactor appears only in [MlsHttpServer](src/main/java/side/scratch/mlsserver/MlsHttpServer.java).
