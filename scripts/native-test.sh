#!/bin/sh
# Smoke test of the native binary: what ships is not what the JVM tests run, and a missing
# reflection or resource entry only shows up at run time. Usage: native-test.sh [path/to/pdft]
set -eu
export LC_ALL="${PDFT_LOCALE:-C.UTF-8}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
BIN="$(realpath "${1:-$ROOT/cli/target/pdft}")"
JAVA="${JAVA_HOME:?set JAVA_HOME (only used to generate sample PDFs)}/bin/java"
WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"' EXIT
cd "$WORK"
"$JAVA" -cp "$ROOT/cli/target/pdft.jar" "$ROOT/scripts/SampleDocs.java" a.pdf b.pdf

fail() { echo "FAIL: $*" >&2; exit 1; }
ok() { "$BIN" "$@" >log 2>&1 || { cat log >&2; fail "pdft $*"; }; }
refuses() { if "$BIN" "$@" >log 2>&1; then fail "expected an error: pdft $*"; fi; }
pages() { n="$("$BIN" info "$1" | awk '/pages:/ {print $2}')"; [ "$n" = "$2" ] || fail "$1 has $n pages, expected $2"; }

ok --version
ok generate-completion
ok merge -b a.pdf b.pdf -o m.pdf;                 pages m.pdf 6
ok split -n 4 -d parts m.pdf;                     pages parts/m-2.pdf 2
refuses split -n 4 -d parts m.pdf
ok pages m.pdf 1-2,z -o sel.pdf;                  pages sel.pdf 3
ok pages m.pdf odd --delete -o del.pdf;           pages del.pdf 3
ok rotate m.pdf -p 1 -o rot.pdf
ok reverse m.pdf -o rev.pdf;                      pages rev.pdf 6
ok interleave a.pdf b.pdf -o il.pdf;              pages il.pdf 6
# every built-in font is a bundled resource
for font in helvetica helvetica-bold times times-bold courier courier-bold; do
    ok stamp m.pdf --font "$font" -o "st-$font.pdf"
done
ok stamp m.pdf -t DRAFT --diagonal -o dr.pdf
TTF="$(find /usr/share/fonts -iname '*.ttf' 2>/dev/null | head -n 1 || true)"
if [ -n "$TTF" ]; then ok stamp m.pdf -t 'Ünïcødé' --font-file "$TTF" -o ttf.pdf; fi
ok overlay m.pdf a.pdf --first b.pdf -o ov.pdf;   pages ov.pdf 6
ok meta m.pdf --title Smoke -o meta.pdf
ok meta meta.pdf; grep -q Smoke log || fail "title not set"
ok encrypt m.pdf -O owner --no-modify -o locked.pdf
refuses reverse locked.pdf -o x.pdf
ok reverse locked.pdf -P owner -o unlocked.pdf;   pages unlocked.pdf 6
ok encrypt m.pdf -O owner -U user -o enc.pdf
refuses info enc.pdf
ok decrypt enc.pdf -P owner -o dec.pdf;           pages dec.pdf 6
ok split m.pdf --at 1-2,3- -d at;                 pages at/m-2.pdf 4
ok split m.pdf --by-bookmark -d by;                pages by/m-2-b.pdf 3
ok text m.pdf -p 4;                                grep -q "b.pdf 1" log || fail "text of page 4"
"$JAVA" "$ROOT/scripts/SampleImages.java" p.jpg p.png p.tiff p.bmp p.gif bw.tiff
ok img2pdf p.jpg p.png p.tiff p.bmp p.gif bw.tiff -o img.pdf; pages img.pdf 6
ok img2pdf p.jpg --page-size a4 -o a4.pdf;         pages a4.pdf 1
echo "native smoke test passed"
