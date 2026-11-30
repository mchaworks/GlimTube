#!/bin/sh
# Phase 7 (Glimfiles motion). Run from the repo root: sh phase7/apply.sh
set -e
G=app/src/main/java/io/github/aedev/flow/ui/components/glim
[ -d app/src/main/java/io/github/aedev/flow ] || { echo "Run this in the GlimTube repo root."; exit 1; }
mkdir -p "$G"
cp phase7/glim/*.kt "$G/"
skipped=0
while read -r sum path; do
  src="phase7/mod/$path"
  if cmp -s "$src" "$path"; then continue; fi
  if echo "$sum  $path" | sha256sum -c - >/dev/null 2>&1; then
    cp "$src" "$path"
  else
    echo "SKIPPED (differs from what I patched): $path"
    skipped=$((skipped + 1))
  fi
done < phase7/shas.txt
rm -rf phase7
echo "done, skipped=$skipped"
