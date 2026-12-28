#!/bin/sh
# Builds the mod and packs it with the program for this system. Needs Java 21, Rust and `cargo install tauri-cli`.
# `build.sh mod` stops after the mod; other arguments go to `cargo tauri build`.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
loader="$here/../../loaders/fabric-1.21.1"
(cd "$loader" && sh ./gradlew remapJar --console=plain)
version=$(sed -n "s/^mod_version *= *//p" "$here/../../version.properties" | tr -d "\r")
mkdir -p "$here/resources"
cp "$loader/build/libs/mcfriend-$version.jar" "$here/resources/borya.jar"
[ "${1:-}" = mod ] && exit 0
cd "$here"
exec cargo tauri build "$@"
