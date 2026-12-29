# Timestamp proofs — what's here and how to verify

This folder is a **secret-free, timestamped commitment**. Everything here is safe to publish.
Two independent timestamps anchor `hashed_keys.md` (and `METHOD.md`) to a date:

| file | what it is |
|---|---|
| `hashed_keys.md` | the SHA3-512 commitment (66 endpoint / key-name / key digests) |
| `METHOD.md` | the exact preimage spec + verification method |
| `manifest.sha256` | SHA-256 of the analyzed artifact and the full evidence set (filenames + hashes only) |
| `hashed_keys.md.ots`, `METHOD.md.ots`, `manifest.sha256.ots` | OpenTimestamps proofs (Bitcoin anchor) |
| `hashed_keys.tsr`, `METHOD.tsr`, `manifest.tsr` | RFC-3161 timestamp tokens from freeTSA |
| `hashed_keys.tsq`, `METHOD.tsq`, `manifest.tsq` | the RFC-3161 requests (provenance; not needed to verify) |
| `freetsa-cacert.pem`, `freetsa-tsa.crt` | freeTSA certificates, to verify the `.tsr` tokens |
| `ots_win_shim.py` | Windows launcher for the `ots` client (see note) |

## Recorded time

- **`hashed_keys.md`** (the key commitment) — RFC-3161 (freeTSA) `2026-12-27 01:56:58 UTC`, SHA-512,
  verified OK; its OpenTimestamps proof is anchored in the Bitcoin blockchain.
- **`METHOD.md`** and **`manifest.sha256`** — re-stamped `2026-12-29` after a wording/path edit that
  removed a project codename (no change to any digest). RFC-3161 (freeTSA, SHA-512) verified OK at
  creation; their OpenTimestamps proofs start as a **PendingAttestation** and anchor into Bitcoin
  within a few hours — run `ots upgrade` then (see below) to complete them.

## Verify the RFC-3161 tokens (any OpenSSL 3.x)

```bash
openssl ts -verify -data hashed_keys.md -in hashed_keys.tsr \
    -CAfile freetsa-cacert.pem -untrusted freetsa-tsa.crt
openssl ts -verify -data METHOD.md -in METHOD.tsr \
    -CAfile freetsa-cacert.pem -untrusted freetsa-tsa.crt
# Expect: "Verification: OK"  (the "not a CA cert" line is a harmless warning)

# Show the asserted time:
openssl ts -reply -in hashed_keys.tsr -text | grep -i "Time stamp"
```

## Complete & verify the OpenTimestamps proofs (do this a few hours after creation)

```bash
ots upgrade METHOD.md.ots           # pulls the Bitcoin attestation once confirmed
ots upgrade manifest.sha256.ots
ots verify  hashed_keys.md.ots       # confirms against the Bitcoin block (needs the file present)
ots info    hashed_keys.md.ots       # hashed_keys.md is already anchored
```

Optionally re-run `ots stamp hashed_keys.md METHOD.md` from a network where more OTS calendars are
reachable, to add a second independent calendar attestation (belt-and-suspenders).

### Windows note — the `ots` client needs a shim here

`python-bitcoinlib` (an `ots` dependency) fails to import on Windows because it loads OpenSSL via
`find_library('ssl')`, which returns nothing, and in OpenSSL 3 the `BN_*`/`EC_*` symbols moved into
`libcrypto`. `ots_win_shim.py` preloads Git-for-Windows' OpenSSL DLLs and points the lookup at
`libcrypto`, then runs the real client. Use it in place of the `ots` command:

```bash
python ots_win_shim.py upgrade hashed_keys.md.ots
python ots_win_shim.py verify  hashed_keys.md.ots
```

(The shim hard-codes `C:\Program Files\Git\mingw64\bin`; adjust if your Git/OpenSSL lives elsewhere.
On Linux/macOS/WSL the plain `ots` command works without the shim.)
