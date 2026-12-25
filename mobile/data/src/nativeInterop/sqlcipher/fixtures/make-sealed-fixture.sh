#!/bin/sh
# Writes the sealed-budget fixture of one SQLCipher version, as the app seals a budget (raw key, sqlcipher_export,
# default settings): make-sealed-fixture.sh [sqlite3.c.gz]. Needs gcc and the OpenSSL headers.
# Synthetic data and a made-up key only. Run it again after every SQLCipher update and add the printed line to
# SealedFixtures.kt; SealedFixturesTest fails until a fixture of the library's version exists.
set -eu
here="$(cd "$(dirname "$0")" && pwd)"
source_gz="${1:-$here/../sqlite3.c.gz}"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
gunzip -c "$source_gz" > "$out/sqlite3.c"
gcc -O1 "-DSRC=\"$out/sqlite3.c\"" "$here/sealed_tool.c" -o "$out/tool" -lcrypto -lpthread -ldl -lm
key="x'000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f'"
version="$("$out/tool" "$out/v.db" "" "pragma cipher_version;" | cut -d' ' -f1)"
"$out/tool" "$out/plain.db" "" \
  "create table payees(id text primary key, name text, tombstone integer default 0);" \
  "insert into payees(id, name) values('p1', 'Synthetic Cafe'), ('p2', 'Synthetic Market');" \
  "create table transactions(id text primary key, account text, amount integer, date integer);" \
  "insert into transactions values('t1', 'a1', -1250, 20261201), ('t2', 'a1', 350000, 20261202);" \
  "pragma user_version = 7;" \
  "attach database '$out/sealed.db' as tandem_export key \"$key\";" \
  "select sqlcipher_export('tandem_export');" \
  "pragma tandem_export.user_version = 7;" \
  "detach database tandem_export;" > /dev/null
name="SealedFixtureV$(echo "$version" | tr . x)"
file="$here/../../../commonTest/shared/app/tandemforactual/data/database/$name.kt"
{
  echo "package app.tandemforactual.data.database"
  echo
  echo "/** A budget sealed by SQLCipher $version; written by make-sealed-fixture.sh, synthetic data, a made-up key. */"
  echo "internal object $name {"
  echo "    val bytes ="
  echo "        listOf("
  base64 -w 100 "$out/sealed.db" | sed 's/.*/            "&",/'
  echo "        ).joinToString(\"\")"
  echo "}"
} > "$file"
echo "wrote $file"
echo "add to SealedFixtures.kt:  \"$version\" to $name.bytes,"
