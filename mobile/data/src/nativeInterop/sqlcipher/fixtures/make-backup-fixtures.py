#!/usr/bin/env python3
"""Writes BackupFixtures.kt: synthetic whole-budget backups built straight from the documented format, not by Tandem's
code, so every platform must read what a third implementation wrote. Synthetic data and a made-up passphrase only.
Needs python3 with `cryptography`: make-backup-fixtures.py"""
import base64, hashlib, io, json, os, sqlite3, struct, tempfile, zipfile
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

PASSPHRASE = "Pässwörd-é-東京 (synthetic)"
SALT = bytes(range(16))
IV = bytes(range(100, 112))
ITERATIONS = 210_000
IDENTITY = b"tandem-budget-backup/v1"
here = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(here, "../../../commonTest/kotlin/app/tandemforactual/data/planning/BackupFixtures.kt")


def database():
    path = tempfile.mktemp(suffix=".sqlite")
    db = sqlite3.connect(path)
    db.executescript(
        "create table payees(id text primary key, name text);"
        "insert into payees values('p1','Café Müller'),('p2','東京ストア');"
        "create table transactions(id text primary key, amount integer);"
        "insert into transactions values('t1',-1250),('t2',350000);"
    )
    db.commit(); db.close()
    data = open(path, "rb").read(); os.remove(path); return data


def planning(name):
    body = lambda **k: k
    return json.dumps({
        "format": "tandem-planning-backup", "budgetId": "fixture-budget", "budgetName": name, "createdOn": "2026-12-01",
        "records": [
            {"id": "goal-1", "type": "planning.goal", "body": body(name="Réserve d’urgence", target=500000)},
            {"id": "debt-1", "type": "planning.debt", "body": body(name="Prêt étudiant", balance=1200000, rate=450)},
            {"id": "settings", "type": "profile.settings", "body": body(country="IN", currency="₹")},
        ],
        "inputs": {"salary": 4200000},
    }, ensure_ascii=False).encode()


def zip_of(metadata, name):
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w", zipfile.ZIP_DEFLATED) as z:
        for entry, data in (("db.sqlite", database()), ("metadata.json", json.dumps(metadata, ensure_ascii=False).encode()),
                            ("tandem-planning.json", planning(name))):
            z.writestr(zipfile.ZipInfo(entry, (2026, 12, 1, 0, 0, 0)), data, zipfile.ZIP_DEFLATED)
    return buffer.getvalue()


def sealed(zip_bytes):
    key = hashlib.pbkdf2_hmac("sha512", PASSPHRASE.encode(), SALT, ITERATIONS, 32)
    return b"TNDMBK01" + struct.pack(">i", ITERATIONS) + SALT + IV + AESGCM(key).encrypt(IV, zip_bytes, IDENTITY)


plain = zip_of({"id": "fixture-budget", "budgetName": "Café Budget", "exportedAt": 1766534400000}, "Café Budget")
e2e = zip_of({"id": "fixture-e2e", "budgetName": "Encrypted 東京 Budget", "exportedAt": 1766534400000,
              "encryptKeyId": "fixture-key-id", "groupId": "fixture-group"}, "Encrypted 東京 Budget")
files = {"PLAIN_ZIP": plain, "SEALED": sealed(plain), "SEALED_E2E": sealed(e2e)}
key = hashlib.pbkdf2_hmac("sha512", PASSPHRASE.encode(), SALT, ITERATIONS, 32)
vectors = {
    "GCM_CIPHERTEXT_HEX": AESGCM(key).encrypt(IV, b"synthetic plaintext \xc3\xa9", IDENTITY).hex(),
}
lines = ["package app.tandemforactual.data.planning", "",
         "/** Written by make-backup-fixtures.py from the documented format: synthetic data, a made-up passphrase. */",
         "internal object BackupFixtures {",
         f'    const val PASSPHRASE = "{PASSPHRASE}"']
for name, value in vectors.items():
    lines.append(f'    const val {name} = "{value}"')
for name, data in files.items():
    text = base64.b64encode(data).decode()
    lines += ["", f"    val {name} =", "        listOf("]
    lines += [f'            "{text[i:i + 100]}",' for i in range(0, len(text), 100)]
    lines.append("        ).joinToString(\"\")")
lines.append("}")
open(OUT, "w").write("\n".join(lines) + "\n")
print("wrote", OUT)
