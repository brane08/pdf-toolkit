#!/bin/sh
# Launches the PDF Tools jar. Override scale with UI_SCALE=1.5 ./pdf-merger.sh
DIR="$(cd "$(dirname "$0")" && pwd)"
export UI_SCALE="${UI_SCALE:-2}"
exec java -jar "$DIR/target/pdf-tools-1.0.0.jar" "$@"
