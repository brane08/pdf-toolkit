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
cat > "$WORK/Gen.java" <<'J'
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
public class Gen {
    public static void main(String[] a) throws Exception {
        for (String n : a) try (var d = new PDDocument()) {
            for (int i = 0; i < 3; i++) {
                var p = new PDPage(); d.addPage(p);
                try (var cs = new PDPageContentStream(d, p)) {
                    cs.beginText(); cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 24);
                    cs.newLineAtOffset(72, 700); cs.showText(n + " " + (i + 1)); cs.endText();
                }
            }
            d.getDocumentInformation().setTitle(n);
            d.save(new java.io.File(n));
        }
    }
}
J
cd "$WORK"
"$JAVA" -cp "$JAR" Gen.java a.pdf b.pdf

# Exercise every subcommand, plus error paths. Add new commands here.
run --help >/dev/null
for c in merge split pages rotate reverse interleave stamp overlay meta encrypt decrypt info; do run "$c" --help >/dev/null; done
run generate-completion >/dev/null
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
echo "metadata updated in $CFG"
