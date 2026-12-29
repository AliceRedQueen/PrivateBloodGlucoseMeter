# hashed_keys.md — commitment method & verification

**Purpose.** `hashed_keys.md` is a cryptographic *commitment*. It publishes a one-way hash of each
secret (and its endpoint/policy name) so that a timestamp on this file proves the preimages were
known at that time — **without disclosing the secrets themselves**. The raw values are held
privately and can be revealed later to prove the match.

**This file contains no secrets and is safe to publish.**

---

## 1. Exact preimage specification (so the digests are reproducible)

For each of the 66 entries, three independent digests are published, in the order they appear on
the line. For each one:

- **Hash function:** SHA3-512 (NIST FIPS 202 Keccak), output as **lowercase hex** (128 chars = 512 bits).
- **Preimage:** the field **value only** — the text to the right of the first `=` in that segment
  of the Azure connection string. The literal labels `Endpoint=`, `SharedAccessKeyName=`,
  `SharedAccessKey=` printed in `hashed_keys.md` are **layout only and are NOT part of the hashed
  bytes.**
- **Separator (`;`):** included **only where it follows the field in the original connection
  string**:
  - `Endpoint` value → **ends with `;`**
  - `SharedAccessKeyName` value → **ends with `;`**
  - `SharedAccessKey` value → **no trailing `;`** (it is the final field)
- **Encoding:** **UTF-8.**
- **No trailing newline**, no BOM, no other padding.

Concretely, from a connection string of the form
`Endpoint=sb://<NS>.servicebus.windows.net/;SharedAccessKeyName=<NAME>;SharedAccessKey=<KEY>`
the three hashed preimages are exactly:

| field | preimage (UTF-8, no newline) |
|---|---|
| Endpoint | `sb://<NS>.servicebus.windows.net/;` |
| SharedAccessKeyName | `<NAME>;` |
| SharedAccessKey | `<KEY>` |

## 2. Self-contained example anyone can reproduce now

All 66 entries share the same policy name, so its digest leaks nothing and can be checked today:

- preimage (UTF-8, no newline): `DefaultFullSharedAccessSignature;`
- SHA3-512: `cd6a6d30a5af3a29eb9b244a9644b1d1ef071346e513b7edd4da37026bf72a1ccffc846e304ec14fb7cbfca1849de088ecb41f13cfd8557c8208e7f4a4cbca18`

Reproduce it:

```bash
printf 'DefaultFullSharedAccessSignature;' | openssl dgst -sha3-512
```
```powershell
# PowerShell (no trailing newline):
$b=[Text.Encoding]::UTF8.GetBytes('DefaultFullSharedAccessSignature;')
$h=[System.Security.Cryptography.SHA3_512]::Create()   # Windows 11 24H2+/.NET 8+
-join ($h.ComputeHash($b) | ForEach-Object { $_.ToString('x2') })
```

This matches the `SharedAccessKeyName=` digest on **every** line of `hashed_keys.md`.

## 3. Full verification at reveal time

When the real connection strings are disclosed (one per line, in index order, in `secrets.txt`),
this regenerates `hashed_keys.md` and confirms every digest:

```python
import hashlib, re
pub = {}
for line in open('hashed_keys.md', encoding='utf-8'):
    m = re.match(r'\s*(\d+)\.\s*Endpoint=([0-9a-f]{128})SharedAccessKeyName=([0-9a-f]{128})SharedAccessKey=([0-9a-f]{128})', line)
    if m: pub[int(m[1])] = (m[2], m[3], m[4])

def h(s): return hashlib.sha3_512(s.encode('utf-8')).hexdigest()   # UTF-8, no newline

ok = 0
for i, cs in enumerate((l.strip() for l in open('secrets.txt', encoding='utf-8') if l.strip()), 1):
    p = cs.split(';')
    ev = p[0].split('=', 1)[1] + ';'          # Endpoint value + ';'
    kn = p[1].split('=', 1)[1] + ';'          # KeyName value + ';'
    kk = p[2].split('=', 1)[1]                # Key value, no ';'
    assert (h(ev), h(kn), h(kk)) == pub[i], f'mismatch at line {i}'
    ok += 1
print(f'verified {ok} lines')
```

---

## 4. Timestamping — don't rely on the Git commit clock

Git commit/author dates are self-reported and rewritable, so anchor this file to something you do
not control. Do **both** if you want belt-and-suspenders. Run these from this folder (the one
containing `hashed_keys.md`).

### 4a. OpenTimestamps (recommended — free, anchors into Bitcoin)

```bash
pip install opentimestamps-client      # provides the `ots` CLI

ots stamp hashed_keys.md               # creates hashed_keys.md.ots (also stamp METHOD.md)
ots stamp METHOD.md

# Wait a few hours for Bitcoin confirmation, then upgrade the proofs:
ots upgrade hashed_keys.md.ots
ots upgrade METHOD.md.ots

# Verify any time (the original file must be present):
ots verify hashed_keys.md.ots
ots info    hashed_keys.md.ots         # shows the attestation / block height
```
Commit `hashed_keys.md`, `METHOD.md`, and the `*.ots` proofs together. The `.ots` is the
authoritative timestamp; GitHub is just convenient storage.

### 4b. RFC-3161 trusted timestamp (independent TSA, e.g. freeTSA.org)

```bash
# 1) build a timestamp request over the file's SHA-512:
openssl ts -query -data hashed_keys.md -sha512 -cert -out hashed_keys.tsq

# 2) send it to a free TSA and save the signed token:
curl -s -H "Content-Type: application/timestamp-query" \
     --data-binary @hashed_keys.tsq https://freetsa.org/tsr -o hashed_keys.tsr

# 3) fetch the TSA's certs once (from https://freetsa.org/): cacert.pem and tsa.crt
# 4) verify:
openssl ts -verify -data hashed_keys.md -in hashed_keys.tsr \
     -CAfile cacert.pem -untrusted tsa.crt
```
Commit `hashed_keys.tsq`, `hashed_keys.tsr`, and the TSA certs (`cacert.pem`, `tsa.crt`) so the
token is verifiable later. A TSA token is a signed assertion of the time; OpenTimestamps is
decentralised. Having both makes the date very hard to dispute.

---

## 5. What this does and does not prove

- **Proves:** that whoever created this file held the exact preimages at or before the timestamp.
  Combined with the publicly distributed app (independently dated by the app store), it shows the
  committed values are the real secrets shipped in the app — established without ever publishing
  them.
- **Does not prove:** that the keys were valid/active, or anything about the servers. No key was
  used, tested, or transmitted; this is a static commitment only.
