# Release metadata, signing and verification (UPD1)

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Implemented 2026-12-22 (PO brief "Pre-release Technical Preparation") in
[`libs/release`](../../libs/release): a maintainer tool and library, in no
product JAR. Direction Q-UPD1–Q-UPD5 [Approved 2026-12-11]; the details
marked below are **[Proposed]** until the PO approves them. **No production
key exists, nothing was published, and nothing here downloads, uploads or
tags anything.**

- [1. Files](#1-files)
- [2. Rules every reader applies](#2-rules-every-reader-applies)
- [3. Release procedure](#3-release-procedure)
- [4. Keys](#4-keys)
- [5. Verifying a download by hand](#5-verifying-a-download-by-hand)
- [6. Evidence](#6-evidence)
- [7. UPD2 and UPD3 proposal](#7-upd2-and-upd3-proposal)
- [8. Decisions required](#8-decisions-required)

## 1. Files

| File | Content | Changes? |
| --- | --- | --- |
| `<product>-<version>.release.json` | Release descriptor: version, commit, Java, protocol range, and per artifact the file name, URL, size, SHA-256 and the exact Minecraft releases validated on each platform | Never |
| `<product>-<channel>.json` | Update manifest: the current releases of one product and channel, with `sequence`, `issued` and `expires` | Replaced by the next sequence |
| `<file>.sig` | One line: `unified-ed25519-v1 <key id> <base64 signature>`, over the exact bytes of the file | With its file |

Products are `unified-client` and `unified-server`. Channels are `stable`,
`beta` and `alpha`; a version's channel follows from its suffix (`rc` is on
`beta`). A manifest lists its own channel and every more stable one, so a
reader needs one file.

The format is in the
[administration specification §8.1](../specifications/unified-server-administration-v1.md#81-manifest-upd1).

### Changes from the 2026-12-11 manifest

| Then | Now | Why |
| --- | --- | --- |
| Products `unified-server-fabric` and `unified-server-paper` | One product, `unified-server` | R4-S1 ships one universal JAR; both platforms are the same bytes |
| One `minecraft` list per release | One list **per platform** of each artifact | The universal 26.4 JAR is validated on Fabric and not on Paper; one list would claim Paper 26.4 |
| `role` and `profile` | Removed | The product is the role; the file name already carries an approved platform suffix when there is one |
| `channel` per release | Derived from the version | It could disagree with the version |
| No provenance | `commit` | Ties the files to the source |
| JSON of any layout | Exactly one valid byte sequence | One comparison rejects unknown, missing, duplicate or reordered keys |

## 2. Rules every reader applies

In this order; any failure means "no information", never an offer.

1. At most 64 KiB, and the signature is by a trusted, not revoked key.
2. `format` is 1, and the document is byte for byte what the generator
   would write. URLs are derived from product, version and file name under
   the compiled-in repository, so a foreign URL cannot appear.
3. Product and channel are the requested ones.
4. `sequence` is not lower than the highest accepted before.
5. `issued` is at most one day ahead of the clock, and `expires` (at most
   366 days after `issued`) is in the future.
6. Every version is publishable (never `-SNAPSHOT`), and each artifact
   lists the version's own Minecraft release on at least one platform.

Minecraft releases newer than the reader are accepted by form, not by the
bundled catalog. Otherwise an installed product could not read the first
manifest that names a new Minecraft release.

A **new key in the JSON needs `format` 2**, published beside format 1 for as
long as format 1 products are supported.

## 3. Release procedure

Only for a release the PO has authorized. Steps marked **offline** run on the
machine that holds the key, without network. Every tool command refuses to
replace an existing file.

1. From the clean release commit, build and accept the artifacts (Release
   profile) and freeze them. Their SHA-256 are in the acceptance report.
2. Build the tool: `./gradlew :libs:release:installDist`. It is
   `libs/release/build/install/unified-release/`; it needs Java 21 or newer
   and nothing else.
3. Describe each product, from the frozen files:

   ```sh
   unified-release describe --product unified-server --version 26.3.0 \
     --commit "$(git rev-parse HEAD)" --java 25 --protocol 1-1 \
     --jar "unified-server-26.3.0.jar=fabric:26.3;paper:26.3" \
     --out unified-server-26.3.0.release.json
   ```

   It fails unless the JAR's own descriptors say the same version and
   platforms and, for the universal server, the same validated releases.
4. Build the manifest from the descriptors of every release that stays
   current, and from the last published manifest (`--first yes` only for the
   very first one):

   ```sh
   unified-release manifest --product unified-server --channel stable \
     --issued 2027-01-10T12:00:00Z --expires 2027-07-09T12:00:00Z \
     --previous published/unified-server-stable.json \
     --release unified-server-26.3.0.release.json --out unified-server-stable.json
   ```

   The times are arguments, so the same input always gives the same bytes. A
   version that was already published may only reappear unchanged.
5. **Offline.** Copy the tool, the JARs, the JSON files and
   `libs/release/keys/trusted-keys.txt`. Compare the JAR hashes with the
   acceptance report. Then sign each JSON file; the tool prints what it is
   about to sign before it asks for the passphrase, and refuses a key that is
   not in the trusted list:

   ```sh
   unified-release sign --file unified-server-stable.json --key /media/key/unified.pem \
     --trusted trusted-keys.txt
   ```

6. Back online, verify the signed set as a user would get it:

   ```sh
   unified-release verify --file unified-server-stable.json --trusted trusted-keys.txt \
     --product unified-server --channel stable --artifacts .
   ```

7. Publish by hand: the draft GitHub Release gets the JARs, descriptors,
   manifests and `.sig` files, and is published only when complete. Then
   download everything and repeat step 6 on the downloaded files.

GitHub's immutable releases (a repository setting, for the PO to enable) lock
the tag and assets after publication. They and artifact attestations are
extra checks for people; the signature is what a product trusts. Hosting is
the project's GitHub (Q-UPD3); no other service is needed.

**Before `expires`**, repeat steps 4–7 with the same releases. **To withdraw a
release**, issue a manifest without it. Its version is never reused.

## 4. Keys

### Creation (PO only, offline)

`unified-release keygen --out /media/key/unified.pem` asks for a passphrase
twice and writes an encrypted PKCS#8 file (PBKDF2-HMAC-SHA256 with 600,000
iterations, AES-256), readable by its owner only. It refuses to write inside
a Git checkout. It prints the public line for
[`trusted-keys.txt`](../../libs/release/keys/trusted-keys.txt). Keep two
copies on separate offline media, and the passphrase elsewhere. OpenSSL reads
the same file, so the key does not depend on this tool.

Create **two** keys before the first release, `current` and `next`, stored
apart. Both public keys ship in the first release; only `current` signs.

### Rotation (planned)

1. Create a new key offline.
2. Remove the old `trusted` line, or change it to `revoked` if it must never
   count again. The former `next` becomes the signing key and the new key
   becomes `next`. At most two keys are trusted.
3. Publish a product release with the new list, **signed by a key the
   installed products already trust** (the former `next`).
4. Record the date and key ids in the release notes.

Products that skipped a rotation still trust the former `next`, so they keep
working. A product that skipped two rotations reports "unknown", and its user
updates by hand.

### Revocation (a key was lost or exposed)

1. Stop using the key. Publish the key id, the date and what to do on the
   project's GitHub, in both languages.
2. Change its line to `revoked`. The line stays for ever, so the key cannot
   be trusted again by mistake.
3. Sign a new manifest with the other key and a higher sequence. Raise it by
   more than one if the exposed key may have signed something: a reader
   rejects any sequence below the highest it accepted.
4. Publish product releases with the new list and a new `next`.

**Limit:** products already installed keep trusting the exposed key until
they are updated. An attacker would also need to control what the project's
GitHub serves. If **both** keys are lost, no installed product can be told
anything; users must be asked to reinstall by hand.

`manifest` numbers strictly by one. For step 3, prepare the skipped sequence
locally and do not publish it.

## 5. Verifying a download by hand

Everyone can check a file against the SHA-256 in the release notes
(`sha256sum`, or `Get-FileHash` on Windows). To check the signature too,
build the tool and run `verify` on the descriptor with `--artifacts`.

## 6. Evidence

`./gradlew :libs:release:build`: 61 tests, 2026-12-22, also in `client.yml`.

| Requirement | Evidence |
| --- | --- |
| Deterministic generation | `ReleaseJsonTest`: committed JSON and signature, compared byte for byte |
| Invalid signatures | `SignatureTest`: every single-bit change of document and signature; foreign, revoked and missing keys; a foreign signature under a trusted id |
| Tampered artifacts | `ReleaseToolTest`: changed byte, wrong size, missing file |
| Malformed metadata | `ReleaseJsonTest`: 30 single changes, 11 garbage inputs, trailing content, oversize; also when validly signed |
| Sequence and expiry | `SignatureTest`: lower sequence, expired, issued in the future |
| Immutability | `ReleaseJsonTest`: a published version with other metadata is refused |
| Disposable keys | `TestKeys` derives them from a public sentence; no key file is in the repository, and `ProductionKeysTest` fails if one is ever trusted |

**Rehearsal** (2026-12-22, not published): the real universal server JAR and
client JAR, built from `66dd815` as `26.3.0-alpha.1`, went through
describe, manifest, keygen, sign and verify with a key that was deleted
afterwards. A false platform claim, the committed (empty) trusted list, an
appended byte and a passphrase from a pipe were all rejected. OpenSSL read a
key the tool wrote.

Not covered: NeoForge and Forge JARs (`describe` refuses them until those
targets exist), and a real GitHub Release.

## 7. UPD2 and UPD3 proposal

**[Proposed]**, not implemented; each needs its own PO brief. Q-UPD1 (opt-in),
Q-UPD5 (download deferred) and "no automatic installation" stand.

### UPD2: discovery

- **Off until asked.** The Updates page in Unified Settings says what a check
  sends (a plain request to GitHub with the Unified version) and has a switch
  and "Check now". No first-start prompt, no pop-up during play.
- **One quiet result.** "Up to date", "Unified X for Minecraft Y is
  available" or "Status unknown", with the time of the last check. A new
  release adds one marker on the Settings entry, not a toast in a world.
- **Only same-target offers.** The installed version is compared only within
  its own Minecraft release and platform. A release for another Minecraft is
  listed separately as information, never as an update.
- **The button opens the release page** after a click. Nothing is downloaded.
- **Architecture:** compile the reading half of `libs/release` (manifest,
  trusted keys, signed manifest) into the client, as `libs/core` is, and add
  one background fetcher in the client. Signing, `describe` and the tool stay
  out. The highest accepted sequence is stored per product and channel.
- **Server companions:** the same check with `updates.check` (default off),
  reported in the log and `/unified status` to administrators only. A server
  never tells a client what to install.

### UPD3: optional download

- **Launcher coexistence first.** Prism Launcher, the Modrinth App and the
  CurseForge app own the `mods/` folder and may undo or duplicate a file put
  there. Unified never writes there. In a managed instance the page only says
  to update in the launcher (Q-UPD6). If detection is uncertain, it assumes a
  managed instance.
- **Download after an explicit click,** to `unified/downloads/` in the game
  folder: size-limited stream to `.part`, size and SHA-256 from the signed
  manifest, then rename. The page then shows the file, its hash and "Open
  folder", with the one manual step: close the game and replace the old JAR.
- **Why no self-replacement:** Windows locks loaded JARs, two copies of one
  mod stop Fabric from starting, and a helper process that edits the mods
  folder looks like malware and can break an instance. The gain is one drag
  and drop.
- **Servers:** no download. Administrators use their own deployment.

**Recommendation:** approve UPD2 for the first update after REL1, and decide
UPD3 only after UPD2 has been used. Distribution through Modrinth
(Q-REL3) would give most players updates in their launcher and may make UPD3
unnecessary.

## 8. Decisions required

| Id | Question | Recommendation |
| --- | --- | --- |
| Q-UPD7 **[Open]** | Approve the format 1 details (§1, §2) | Approve |
| Q-UPD8 **[Open]** | Manifest validity. Shorter limits an attacker more but needs offline signing more often | 180 days, renewed with each release; the tool allows up to 366 |
| Q-UPD9 **[Open]** | When the PO creates the two production keys | When REL1 is scheduled, before its release commit, because their public halves ship in it once UPD2 exists |
| Q-UPD10 **[Open]** | Enable GitHub immutable releases | Yes, before REL1 |
