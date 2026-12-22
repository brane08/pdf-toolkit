#!/bin/sh
# Runs the CLI jar under GraalVM's tracing agent across every subcommand and merges the
# observed reflection/JNI/resource usage into cli's native-image metadata.
set -eu
# Non-ASCII arguments below must reach the JVM intact.
export LC_ALL="${PDFT_LOCALE:-C.UTF-8}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CFG="$ROOT/cli/src/main/resources/META-INF/native-image/com.github.brane08.pdf/pdf-toolkit-cli"
JAR="$ROOT/cli/target/pdft.jar"
JAVA="${JAVA_HOME:?set JAVA_HOME to GraalVM}/bin/java"
WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"' EXIT
mkdir -p "$CFG"

run() { "$JAVA" -Djava.awt.headless=true -agentlib:native-image-agent=config-merge-dir="$CFG" -jar "$JAR" "$@"; }

# Sample input: generate PDFs via the CLI's own dependencies.
cd "$WORK"
"$JAVA" -cp "$JAR" "$ROOT/scripts/SampleDocs.java" a.pdf b.pdf

# Exercise every subcommand, plus error paths. Add new commands here.
run --help >/dev/null
for c in merge split pages rotate reverse interleave stamp overlay meta encrypt decrypt info text img2pdf; do run "$c" --help >/dev/null; done
run generate-completion >/dev/null
"$JAVA" -cp "$JAR" "$ROOT/scripts/SampleImages.java" p.jpg p.png p.tiff p.bmp p.gif bw.tiff bw.png
run merge a.pdf b.pdf -o m.pdf >/dev/null
run merge -f -b a.pdf b.pdf -o m.pdf >/dev/null
run info m.pdf >/dev/null
run split -n 2 -d parts m.pdf >/dev/null
run pages m.pdf 1-2,z -o sel.pdf >/dev/null
run pages m.pdf odd --delete -o del.pdf >/dev/null
run pages m.pdf 1,1,z -o dup.pdf >/dev/null
run rotate m.pdf -a 90 -p 1 -o rot.pdf >/dev/null
run reverse m.pdf -o rev.pdf >/dev/null
run interleave a.pdf b.pdf -o il.pdf >/dev/null
run stamp m.pdf -o st1.pdf >/dev/null
run stamp rot.pdf -t 'Page {n} of {total}' -p 2- --position top-right --color '#c00000' --under -o st2.pdf >/dev/null
run stamp m.pdf -t CONFIDENTIAL --diagonal --font times-bold -o st3.pdf >/dev/null
TTF="$(find /usr/share/fonts -iname '*.ttf' 2>/dev/null | head -n 1 || true)"
if [ -n "$TTF" ]; then run stamp m.pdf -t 'Ünïcødé' --font-file "$TTF" -o st4.pdf >/dev/null; fi
run overlay m.pdf a.pdf -o ov1.pdf >/dev/null
run overlay m.pdf a.pdf --first b.pdf --on-top -p 1-2 -o ov2.pdf >/dev/null
run overlay m.pdf a.pdf --cycle -o ov3.pdf >/dev/null
run meta m.pdf >/dev/null
run meta m.pdf --title T --set Project=x --set CreationDate=2024-05-01 -o meta1.pdf >/dev/null 2>&1
run meta meta1.pdf --strip -o meta2.pdf >/dev/null
run encrypt m.pdf -O owner -U user --no-print --no-copy -o enc.pdf >/dev/null
run encrypt m.pdf -O owner -o enc2.pdf >/dev/null
echo user | run info -P - enc.pdf >/dev/null
echo owner | run decrypt enc.pdf -P - -o dec.pdf >/dev/null
run info missing.pdf 2>/dev/null || true
run info enc.pdf 2>/dev/null || true
run decrypt enc.pdf -P user -o x.pdf 2>/dev/null || true
run pages m.pdf 99 -o x.pdf 2>/dev/null || true
run stamp m.pdf -t '☺' -o x.pdf 2>/dev/null || true
run encrypt m.pdf -O owner --no-modify -o locked.pdf >/dev/null
run reverse locked.pdf -o x.pdf 2>/dev/null || true
run reverse locked.pdf -P owner -o rev2.pdf >/dev/null 2>&1
run merge -b locked.pdf a.pdf -P owner -o m2.pdf >/dev/null 2>&1
run meta locked.pdf -P owner --title T -o meta3.pdf >/dev/null 2>&1
run split m.pdf --at 1-2,3- -d at >/dev/null
run split m.pdf --by-bookmark -f -d by >/dev/null 2>&1 || true
run merge -f -b a.pdf b.pdf -o m.pdf >/dev/null
run split m.pdf --by-bookmark -d by2 >/dev/null
run text m.pdf -p 2,1 >/dev/null
run text m.pdf -o t.txt
run img2pdf p.jpg p.png p.tiff p.bmp p.gif bw.tiff bw.png -o img.pdf >/dev/null
run img2pdf p.jpg --page-size a4 --margin 20 --dpi 150 -o img2.pdf >/dev/null
echo "metadata updated in $CFG"
