#!/bin/sh
# Compiles the Tailwind utilities the pages use into one stylesheet, for the production image.
# In development the browser does this job (docs/frontend-stack.md). The source is the same block
# of layouts/base.html in both cases, so there is nothing to keep in step.
#
# Usage: scripts/compile-styles.sh <output.css>    (needs Node)
set -eu

TAILWIND=4.3.3 # the version of resources/core/js/tailwind-browser.js
ROOT=$(cd "$(dirname "$0")/.." && pwd)
case $1 in
  /*) OUTPUT=$1 ;;
  *) OUTPUT=$PWD/$1 ;; # it changes folder below
esac
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

cd "$WORK"
npm init -y >/dev/null
npm install --silent --no-audit --no-fund "tailwindcss@$TAILWIND" "@tailwindcss/cli@$TAILWIND"

# Classes are written in the templates and also built in the page scripts and in a few Java classes.
{
  echo '@import "tailwindcss" source(none);'
  echo "@source \"$ROOT/src/main/webapp/WEB-INF/templates\";"
  echo "@source \"$ROOT/src/main/webapp/resources/core/js/**/*.js\";"
  echo "@source not \"$ROOT/src/main/webapp/resources/core/js/*.min.js\";"
  echo "@source not \"$ROOT/src/main/webapp/resources/core/js/*.prod.js\";"
  echo "@source not \"$ROOT/src/main/webapp/resources/core/js/tailwind-browser.js\";"
  echo "@source \"$ROOT/src/main/java/com/valhalla\";"
  sed -n '/type="text\/tailwindcss">$/,/<\/style>/p' \
    "$ROOT/src/main/webapp/WEB-INF/templates/layouts/base.html" | sed '1d;$d'
} >input.css
grep -q '@theme' input.css || {
  echo "The Tailwind block of layouts/base.html was not found" >&2
  exit 1
}
npx tailwindcss --input input.css --output "$OUTPUT" --minify
