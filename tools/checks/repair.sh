#!/bin/sh
# Two people on a real server who work the same machine with a real mouse: what one of them turns or throws, the other has to see. Then Ada holds the
# wheel of the pressure one, and the needle has to rise for Ben as well. Linux only, about two minutes, needs xvfb, xdotool and imagemagick. Usage: sh tools/checks/repair.sh. Pictures: run-repair/out.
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
    printf 'version:3955\nrenderDistance:3\nsimulationDistance:5\nmaxFps:20\nrawMouseInput:false\nenableVsync:false\nonboardAccessibility:false\npauseOnLostFocus:false\njoinedFirstServer:true\ntutorialStep:none\nskipMultiplayerWarning:true\nsoundCategory_master:0.0\ngraphicsMode:0\n' > "$home/options.txt"
    Xvfb :8$n -screen 0 854x480x24 > /dev/null 2>&1 & pids="$pids $!"
    (cd "$home" && DISPLAY=:8$n LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LP_NUM_THREADS=2 ALSOFT_DRIVERS=null JVM="-Xmx1500m" \
        exec sh "$root/build/run_client.sh" --username $who --width 854 --height 480 --quickPlayMultiplayer localhost:25598 > "$home/game.log" 2>&1) & pids="$pids $!"
done
for i in $(seq 150); do [ "$(grep -c 'joined the game' "$work/server.log")" -ge 2 ] && break; sleep 1; done
[ "$(grep -c 'joined the game' "$work/server.log")" -ge 2 ] || { echo 'not everybody got in'; exit 1; }
for c in "gamerule sendCommandFeedback false" "gamerule doDaylightCycle false" "time set 6000" "effect give @a minecraft:resistance infinite 5 true" "tp Ada 0.1 -60 0.9 0 0" "tp Ben 0.9 -60 0.9 0 0"; do tell "$c"; done
sleep 8
mouse() { d=$1; shift; DISPLAY=:8$d xdotool "$@"; }
for d in 1 2; do mouse $d search --onlyvisible --name Minecraft windowfocus --sync %@; mouse $d mousemove 427 240 click 1; sleep 0.5; mouse $d click 3; done; sleep 1
make() { tell "execute positioned 0.5 -60 0.5 as Ada run tp Ada 0.1 -60 0.9 0 0"; tell "execute as Ada at Ada run halcyon repair $1"; sleep 2; }   # hangs at 0 -59 2, its middle at 0.5 -58.38 3
aim() { tell "execute as $1 at @s anchored eyes run tp @s ~ ~ ~ facing $(echo "0.5 - ($2)" | bc -l) $(echo "$3 - 58.38" | bc -l) 2.87"; sleep 0.7; }   # so far right of the middle, and so far up
same() { for d in 1 2; do who=$([ $d = 1 ] && echo Ada || echo Ben); tell "tp @a 0.5 -60 -7 0 0"; tell "tp $who 0.5 -60 0.6 0 0"; sleep 1.2; DISPLAY=:8$d import -window root "$work/out/$1-$d.png"; done   # one after the other, or they push each other
    for d in 1 2; do convert "$work/out/$1-$d.png" -crop 330x220+262+125 +repage "$work/out/$1-$d-machine.png"; done
    echo "$1: $(compare -metric AE -fuzz 12% "$work/out/$1-1-machine.png" "$work/out/$1-2-machine.png" null: 2>&1) of 72600 pixels differ between Ada and Ben"; tell "tp Ada 0.1 -60 0.9 0 0"; tell "tp Ben 0.9 -60 0.9 0 0"; tell "data get block 0 -59 2 Puzzle"; sleep 0.5; }
make "breakers 3"; same breakers_before
aim Ada -0.695 0.27; mouse 1 click 3; aim Ben 0.115 -0.31; mouse 2 click 3; sleep 0.6; same breakers_after   # one switch each
make "pipes 0"; for v in 0.22 -0.04 -0.30; do aim Ada -0.13 $v; mouse 1 click 3; aim Ben 0.13 $v; mouse 2 click 3; done; sleep 0.6; same pipes_after
make "signal 0"; same signal_before; aim Ben -0.26 -0.42; mouse 2 mousedown 3; sleep 0.3; mouse 2 mousemove_relative 60 0; sleep 0.4; mouse 2 mouseup 3; sleep 0.4; same signal_after
make "pressure 0"; aim Ada 0.36 0.05; tell "data get block 0 -59 2 Puzzle"; mouse 1 mousedown 3; sleep 1.1; tell "data get block 0 -59 2 Puzzle"; DISPLAY=:82 import -window root "$work/out/pressure_ben_sees.png"; mouse 1 mouseup 3; sleep 0.4
tell stop; sleep 3
grep -E 'CHECK repair|block data|ERROR|Exception' "$work/server.log" | sed 's/.*INFO\] *//' | cut -c1-260
grep -hE '(WARN|ERROR)\].*halcyon|Exception' "$work"/*/game.log | grep -v "Error loading class\|ShaderInstance" | head -5
