#!/bin/sh
# Somebody is teleported out of a lift that is on its way, sat down above and in the red dark, and has to be where they were put and on nothing. Then they leave the game in the seat and come back to
# a car they can call from inside, and last they come back with a seat saved with them in the wrong world, as the mod did it until January 2027: they have to wake up at the spawn (20, 200, 40).
# Linux only, about three minutes, 8 GB. Needs Xvfb, xdotool and imagemagick. Usage: sh tools/checks/lift_leave.sh. Pictures go to run-leave/out.
cd "$(dirname "$0")/../.." || exit 1
root=$PWD
sh ./gradlew -I tools/checks/run_lines.gradle runLines --console=plain > /tmp/leave_build.log 2>&1 || { echo "does not build"; tail -30 /tmp/leave_build.log; exit 1; }
sh ./gradlew --stop > /dev/null 2>&1
work=$root/run-leave
mkdir -p "$work/out" "$work/server" "$work/Ada"
rm -f "$work"/out/*
rm -rf "$work/server/world"
pids=""
trap 'kill $pids 2>/dev/null' EXIT; trap 'exit 1' INT TERM
echo "eula=true" > "$work/server/eula.txt"
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nview-distance=4\nsimulation-distance=4\nspawn-protection=0\ngamemode=creative\ndifficulty=peaceful\nserver-port=25597\nspawn-monsters=false\nspawn-animals=false\nallow-flight=true\n' > "$work/server/server.properties"
rm -f "$work/console"; mkfifo "$work/console"
(cd "$work/server" && JVM="-Xmx2g" exec sh "$root/build/run_server.sh" < "$work/console" > "$work/server.log" 2>&1) & pids="$pids $!"
exec 3> "$work/console"
tell() { echo "$*" >&3; }
enter() {
    before=$(grep -c "Ada joined the game" "$work/server.log")
    (cd "$work/Ada" && DISPLAY=:83 LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LP_NUM_THREADS=3 ALSOFT_DRIVERS=null JVM="-Xmx2g" \
        exec sh "$root/build/run_client.sh" --username Ada --width 854 --height 480 --quickPlayMultiplayer localhost:25597 > "$work/Ada/game.log" 2>&1) & last=$!; pids="$pids $last"
    for i in $(seq 150); do [ "$(grep -c "Ada joined the game" "$work/server.log")" -gt $before ] && { sleep 6; return; }; sleep 1; done
    echo "Ada did not get in"; tail -5 "$work/Ada/game.log"; exit 1
}
printf 'version:3955\nrenderDistance:3\nsimulationDistance:5\nmaxFps:30\nenableVsync:false\nonboardAccessibility:false\npauseOnLostFocus:false\njoinedFirstServer:true\ntutorialStep:none\nskipMultiplayerWarning:true\nsoundCategory_master:0.0\ngraphicsMode:0\n' > "$work/Ada/options.txt"
Xvfb :83 -screen 0 854x480x24 > /dev/null 2>&1 & pids="$pids $!"
for i in $(seq 90); do grep -q 'Done (' "$work/server.log" && break; sleep 1; done
grep -q 'Done (' "$work/server.log" || { echo 'the server did not start'; tail -20 "$work/server.log"; exit 1; }
shot() { import -display :83 -window root "$work/out/$1.png"; }
waitfor() { # waitfor TEXT SECONDS: until the server says it again
    n=$(grep -c "$1" "$work/server.log"); i=0
    while [ "$(grep -c "$1" "$work/server.log")" -le "$n" ] && [ $i -lt $(($2 * 5)) ]; do sleep 0.2; i=$((i + 1)); done
}
state() { tell "say STATE $1"; tell "data get entity Ada Pos"; tell "data get entity Ada Dimension"; tell "data get entity Ada RootVehicle.Entity.Pos"; sleep 1; shot "$1"; }
away() { tell "execute in minecraft:overworld run tp Ada 40.5 200 40.5 0 0"; }
press() { DISPLAY=:83 xdotool search --onlyvisible --name Minecraft windowfocus; sleep 0.3; DISPLAY=:83 xdotool mousedown 3; sleep 0.15; DISPLAY=:83 xdotool mouseup 3; }
ride() { tell "execute in minecraft:overworld run tp Ada 0.5 200 17.5 -140 2"; sleep 4; press; } # the button inside
back() { tell "kick Ada"; kill $last 2>/dev/null; sleep 6; enter; }
enter
for c in "gamerule sendCommandFeedback true" "gamerule doMobSpawning false" "gamerule doDaylightCycle false" "time set 6000" "setworldspawn 20 200 40" "fill -8 199 -6 48 199 48 halcyon:annex_concrete" "tp Ada 0.5 200 0.5 0 0"; do tell "$c"; done
sleep 6
tell "execute as Ada at @s run halcyon lift"; sleep 4

ride; sleep 4; away; sleep 2; state 1_sat_above_then_away; shot 1_look
waitfor "no such line" 11 # the empty car goes on, and has to be called back
tell "execute in minecraft:overworld run tp Ada 2.9 200 11.3 -14 3"; sleep 2; press; waitfor "goes from stop" 20; waitfor "BOARDING" 20; sleep 7
press; waitfor "goes from stop" 30; away; sleep 3; state 2_dark_then_away
waitfor "no such line" 12
tell "execute in minecraft:overworld run tp Ada 2.9 200 11.3 -14 3"; sleep 2; press; waitfor "goes from stop" 20; waitfor "BOARDING" 20; sleep 7
press; sleep 3; state 3_before_leaving
tell "kick Ada"; kill $last 2>/dev/null; sleep 4; enter; state 4_left_the_game_in_the_seat
tell "tp Ada 0.5 200 17.5 -140 2"; sleep 2; press; waitfor "goes from stop" 15; sleep 7; state 5_called_it_from_inside
tell "kick Ada"; kill $last 2>/dev/null; sleep 4 # and now as the mod used to save people
python3 -I - "$work"/server/world/playerdata/*.dat <<'PY'
import gzip, struct, sys
f = sys.argv[1]
d = gzip.decompress(open(f, 'rb').read())
name = lambda s: struct.pack('>H', len(s)) + s.encode()
ids = struct.pack('>i4i', 4, 1, 2, 3, 4)
pos = b'\x09' + name('Pos') + b'\x06' + struct.pack('>i3d', 3, 28678.26, 100, 7.5)
seat = b'\x08' + name('id') + name('halcyon:seat') + b'\x0b' + name('UUID') + ids + pos + b'\x01' + name('Locked') + b'\x01' + b'\x01' + name('Sat') + b'\x01' + b'\x00'
tag = b'\x0a' + name('RootVehicle') + b'\x0b' + name('Attach') + ids + b'\x0a' + name('Entity') + seat + b'\x00'
assert b'RootVehicle' not in d, 'the seat was saved'
open(f, 'wb').write(gzip.compress(d[:-1] + tag + b'\x00')) # the root has no name and ends with the file
PY
enter; state 6_was_stuck
tell stop; sleep 5
sed 's/.*INFO\] *//' "$work/server.log" | grep -E 'STATE|entity data|Found no|Lift 0|SEAT|is left by|BOARDING|No entity|moved wrongly|Killed|Teleported' | cut -c1-200
grep -hE '(WARN|ERROR)\].*halcyon|Exception' "$work"/Ada/game.log "$work/server.log" | grep -v "Error loading class\|ShaderInstance" | sort | uniq -c | head
