#!/bin/sh
# Runs tests/run.groovy with `groovy` if installed, otherwise with the Groovy jars of a Gradle distribution (>= 8.x).
cd "$(dirname "$0")/.." || exit 1
if command -v groovy >/dev/null 2>&1; then exec groovy tests/run.groovy; fi
for LIB in "$HOME"/.gradle/wrapper/dists/*/*/gradle-*/lib; do
  J=$(ls "$LIB"/groovy-4*.jar 2>/dev/null | head -1)
  if [ -n "$J" ]; then
    CP=$(ls "$LIB"/groovy-4*.jar "$LIB"/groovy-json-4*.jar | tr '\n' ':')
    exec java -cp "$CP" groovy.ui.GroovyMain tests/run.groovy
  fi
done
echo "no groovy found" >&2; exit 2
