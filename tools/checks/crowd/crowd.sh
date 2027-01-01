#!/bin/bash
# How a real dedicated server holds up with a crowd on it. Stand-in players (real connections, no game) walk, fight, die and come back.
#   crowd.sh NAME JAR|none PLACE STEP,STEP.. [WARM] [MEASURE] [jfr]
# JAR: a halcyon server jar by full path, or none for plain Minecraft with TaCZ. PLACE: top (all near the spawn), wide (400 blocks apart), floorN (0 to 24) or allN (spread over the first N floors).
# STEPS: how many players in all at each step. Example: crowd.sh after $PWD/build/libs/halcyon-0.1.0-server.jar all25 10,33 25 20 jfr
# A step that repeats the last number measures again once things have settled. HEAP, PORT, VD, SD (view and simulation distance), PRE and POST from outside.
# Needs /tmp/crowd/srv, a NeoForge 21.1.268 server (installer --installServer), and gradlew serverJar run once. Results: /tmp/crowd/runs/NAME.
# One run at a time, or they spoil each other's times. Then: python3 prof.py /tmp/crowd/runs/NAME/x.jfr says where the time went.
here=$(cd "$(dirname "$0")" && pwd); root=$(cd "$here/../../.." && pwd); W0=/tmp/crowd
N=$1 J=$2 P=$3 S=$4 W=${5:-25} M=${6:-20} JFR=$7; D=$W0/runs/$N; rm -rf "$D"; mkdir -p "$D/mods" "$W0/out"
cp_=$root/build/moddev/artifacts/neoforge-21.1.268.jar:$root/build/classes/java/main:$(find ~/.gradle/caches/modules-2 "$W0/srv/libraries" -name '*.jar' | grep -v sources | tr '\n' ':')
rm -rf "$W0/out"; mkdir -p "$W0/out"
javac -nowarn -d "$W0/out" -cp "$cp_" "$here"/src/crowd/*.java 2>&1 | grep -A3 'error' && exit 1
cp -r "$here"/res/* "$W0/out/"; jar cf "$D/mods/crowd.jar" -C "$W0/out" . 2>/dev/null
cd "$D" || exit 1
ln -s "$W0/srv/libraries" libraries; cp "$W0/srv/run.sh" .; echo eula=true > eula.txt
echo "-Xmx${HEAP:-7g} -Xms${HEAP:-7g} ${JFR:+-XX:StartFlightRecording=filename=$D/x.jfr,settings=profile}" > user_jvm_args.txt
printf "online-mode=false\nserver-port=${PORT:-25701}\nview-distance=${VD:-10}\nsimulation-distance=${SD:-10}\nlevel-seed=5\nmax-players=300\nspawn-protection=0\nmax-tick-time=-1\ndifficulty=normal\n" > server.properties
cp "$(find ~/.gradle/caches/modules-2 -name 'timeless-and-classics-zero-1028108-9623169.jar' | head -1)" mods/
[ "$J" = none ] || cp "$J" mods/halcyon-server.jar
mkfifo con; exec 3<>con; sh run.sh nogui < con > srv.log 2>&1 &
exec 3<>"$D/con"; t() { echo "$*" >&3; }
for i in $(seq 120); do grep -q 'Done (' "$D/srv.log" && break; sleep 1; done
if [ "$J" != none ]; then t crowd add 1 top; sleep 4; t execute as Bot1 at Bot1 run halcyon lift; sleep 3; t crowd clear; sleep 2; fi
t "time set 6000"; [ -n "$PRE" ] && t "$PRE"
have=0
for s in ${S//,/ }; do [ $s -gt $have ] && t crowd add $((s-have)) $P; have=$s; sleep $W; t crowd reset; sleep $M; t crowd report $P-$s; sleep 2; done
eval "$POST"; t save-all flush; sleep 4; du -sm world | cut -f1 | sed "s#^# world MB: #"
t stop; for i in $(seq 25); do kill -0 %1 2>/dev/null || break; sleep 1; done; kill %1 2>/dev/null
grep "CROWD " srv.log | sed 's/.*CROWD//' | cut -c1-330 | tail -40
echo "== errors"; grep -E 'ERROR|Exception' srv.log | sort | uniq -c | sort -rn | cut -c1-250 | head -12
