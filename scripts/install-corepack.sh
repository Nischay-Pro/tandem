#!/bin/sh
# Installs Corepack, verified by hash, into a Node.js image that no longer bundles it. Corepack then fetches the pnpm
# that package.json's packageManager field pins and checks it against the hash there.
set -eu

version="0.37.0"
sha512="514c0655b4f1ef3deda2b51d2625ee957ca16d4e53d4a0a95da984e6897408ea0ed7bf9bae97f6ea3cb97a166f1b42e8e2d8f6291235fdcee8424858196ad38b"

prefix="$(npm prefix --global)"
work="$(mktemp -d)"
trap 'rm -rf -- "$work"' EXIT

tarball="$(cd "$work" && npm pack --silent "corepack@$version")"
(cd "$work" && printf '%s  %s\n' "$sha512" "$tarball" | sha512sum -c -)

rm -rf "$prefix/lib/node_modules/corepack"
mkdir -p "$prefix/lib/node_modules/corepack"
tar -xzf "$work/$tarball" -C "$prefix/lib/node_modules/corepack" --strip-components=1 --no-same-owner
ln -sf ../lib/node_modules/corepack/dist/corepack.js "$prefix/bin/corepack"
"$prefix/bin/corepack" enable pnpm
