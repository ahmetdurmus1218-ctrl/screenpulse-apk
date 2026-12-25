#!/bin/sh
# What cinema.js needs beside it, not in git: three.js, opentype.js and the font Cinzel (OFL). Run once here (needs npm).
set -e; cd "$(dirname "$0")"; mkdir -p lib cinzel; t=$(mktemp -d); (cd "$t" && npm pack --silent three@0.170.0 opentype.js@1.3.4 @fontsource/cinzel@5.3.1 >/dev/null && for f in *.tgz; do mkdir "${f%.tgz}" && tar xzf "$f" -C "${f%.tgz}" --strip-components=1; done)
cp "$t"/three-*/build/three.module.min.js "$t"/three-*/examples/jsm/loaders/SVGLoader.js "$t"/opentype.js-*/dist/opentype.module.js lib/; cp "$t"/fontsource-cinzel-*/files/cinzel-latin-700-normal.woff "$t"/fontsource-cinzel-*/files/cinzel-latin-ext-700-normal.woff cinzel/; rm -r "$t"; echo ok
