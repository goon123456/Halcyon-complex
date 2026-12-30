#!/bin/sh
# Two people on a real server who work the same panel: Ada clicks with a real mouse, and Ben's screen has to show the same. Then Ben finishes the pressure
# one that Ada holds the wheel of. Linux only, about two minutes, needs xvfb, xdotool and imagemagick. Usage: sh tools/checks/repair.sh. Pictures: run-repair/out.
cd "$(dirname "$0")/../.." || exit 1
root=$PWD; work=$root/run-repair
sh ./gradlew -I tools/checks/run_lines.gradle runLines --console=plain > /dev/null 2>&1 || { echo "does not build"; exit 1; }
rm -rf "$work"; mkdir -p "$work/out" "$work/server"
pids=""
trap 'kill $pids 2>/dev/null; pkill -f "$work"' EXIT; trap 'exit 1' INT TERM
echo "eula=true" > "$work/server/eula.txt"
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nview-distance=4\nsimulation-distance=4\nspawn-protection=0\ngamemode=survival\nserver-port=25598\nspawn-monsters=false\nspawn-animals=false\n' > "$work/server/server.properties"
mkfifo "$work/console"
(cd "$work/server" && JVM="-Xmx1g" exec sh "$root/build/run_server.sh" < "$work/console" > "$work/server.log" 2>&1) & pids="$pids $!"
exec 3> "$work/console"
tell() { echo "$*" >&3; }
for i in $(seq 90); do grep -q 'Done (' "$work/server.log" && break; sleep 1; done
grep -q 'Done (' "$work/server.log" || { echo 'the server did not start'; tail -20 "$work/server.log"; exit 1; }
n=0
for who in Ada Ben; do
    n=$((n+1)); home=$work/$who; mkdir -p "$home"
    printf 'version:3955\nrenderDistance:3\nsimulationDistance:5\nmaxFps:20\nenableVsync:false\nonboardAccessibility:false\npauseOnLostFocus:false\njoinedFirstServer:true\ntutorialStep:none\nskipMultiplayerWarning:true\nsoundCategory_master:0.0\ngraphicsMode:0\n' > "$home/options.txt"
    Xvfb :8$n -screen 0 854x480x24 > /dev/null 2>&1 & pids="$pids $!"
    (cd "$home" && DISPLAY=:8$n LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LP_NUM_THREADS=2 ALSOFT_DRIVERS=null JVM="-Xmx1500m" \
        exec sh "$root/build/run_client.sh" --username $who --width 854 --height 480 --quickPlayMultiplayer localhost:25598 > "$home/game.log" 2>&1) & pids="$pids $!"
done
for i in $(seq 150); do [ "$(grep -c 'joined the game' "$work/server.log")" -ge 2 ] && break; sleep 1; done
[ "$(grep -c 'joined the game' "$work/server.log")" -ge 2 ] || { echo 'not everybody got in'; exit 1; }
for c in "gamerule sendCommandFeedback false" "gamerule doDaylightCycle false" "time set 18000" "effect give @a minecraft:resistance infinite 5 true" "tp Ada 0 -60 0 0 0" "tp Ben 0 -60 0 0 0"; do tell "$c"; done
sleep 8
both() { tell "execute as Ada at Ada run halcyon repair $1"; tell "execute as Ben at Ben run halcyon repair $1"; sleep 2; }
shots() { for d in 1 2; do DISPLAY=:8$d import -window root "$work/out/$1-$d.png"; done; echo "$1: $(compare -metric AE -fuzz 12% "$work/out/$1-1.png" "$work/out/$1-2.png" null: 2>&1) of 409920 pixels differ between Ada and Ben"; }
mouse() { d=$1; shift; DISPLAY=:8$d xdotool "$@"; }
both "breakers 3"; shots breakers_before
mouse 1 mousemove 303 115 click 1; sleep 0.6; mouse 2 mousemove 400 262 click 1; sleep 0.6   # one switch each
mouse 1 mousemove 5 5; mouse 2 mousemove 5 5; sleep 0.6; shots breakers_after
both "pipes 3"; mouse 1 mousemove 427 115 click 1; sleep 0.4; mouse 1 mousemove 380 170 click 1; mouse 1 mousemove 5 5; mouse 2 mousemove 5 5; sleep 0.8; shots pipes_after
both "pressure 0"; mouse 1 mousemove 5 5; mouse 2 mousemove 5 5; sleep 0.5
mouse 1 mousedown 1; sleep 1; shots pressure_ada_holds; mouse 1 mouseup 1; sleep 0.4
tell stop; sleep 3
grep -E 'CHECK repair|ERROR|Exception' "$work/server.log" | sed 's/.*INFO\] *//' | cut -c1-200
grep -hE '(WARN|ERROR)\].*halcyon|Exception' "$work"/*/game.log | grep -v "Error loading class\|ShaderInstance" | head -5
