#!/bin/sh
# Launches the PDF Tools GUI. Override scale with UI_SCALE=1.5 ./pdf-tools.sh
DIR="$(cd "$(dirname "$0")" && pwd)"
JAR="$DIR/pdf-tools.jar"                                  # installed layout (make install-gui)
[ -f "$JAR" ] || JAR="$DIR/gui/target/pdf-tools-1.0.0.jar" # source checkout
export UI_SCALE="${UI_SCALE:-2}"
exec java -jar "$JAR" "$@"
