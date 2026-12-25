#!/bin/sh
# What cinema.js needs beside it, not in git: three.js, opentype.js and the font Anton (OFL). Run once here (needs npm).
set -e; cd "$(dirname "$0")"; mkdir -p lib anton; t=$(mktemp -d); (cd "$t" && npm pack --silent three@0.170.0 opentype.js@1.3.4 @fontsource/anton@5.3.1 >/dev/null && for f in *.tgz; do mkdir "${f%.tgz}" && tar xzf "$f" -C "${f%.tgz}" --strip-components=1; done)
cp "$t"/three-*/build/three.module.min.js "$t"/opentype.js-*/dist/opentype.module.js lib/; cp "$t"/fontsource-anton-*/files/anton-latin-400-normal.woff "$t"/fontsource-anton-*/files/anton-latin-ext-400-normal.woff anton/; rm -r "$t"; echo ok
