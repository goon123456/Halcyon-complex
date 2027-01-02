#!/bin/sh
# Builds halcyon-smite.jar against the classes of a Halcyon checkout that has run "sh ./gradlew -I tools/checks/run_lines.gradle runLines" once. Usage: sh build.sh REPO
cd "$(dirname "$0")" || exit 1
CP=$(grep -o "\-cp '[^']*'" "$1/build/run_server.sh" | sed "s/-cp '//; s/'$//")
rm -rf out && mkdir out && javac -nowarn --release 21 -d out -cp "$CP" src/com/halcyon/smite/Smite.java 2>&1 | grep -v "Picked up"
cp -r res/META-INF out/ && (cd out && rm -f ../halcyon-smite.jar && zip -q -r ../halcyon-smite.jar .) && ls -l halcyon-smite.jar
