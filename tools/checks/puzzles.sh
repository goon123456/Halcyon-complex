#!/bin/sh
# Two people on a real server in the rooms that are one puzzle each. The cable: Ben dies with it in his hand, Ada drags it, her game goes away halfway, Ben does it, she comes back.
# The line: both work it, Ada goes down halfway, Ben finishes. The choir: the grate comes down on Ada, Ben leaves, the server starts again, Ada finishes.
# After each they ride down together. Linux only, about eight minutes, 12 GB. Needs Xvfb, xdotool and imagemagick.
# Usage: sh tools/checks/puzzles.sh [cable] [fitting] [choir]. Pictures go to run-puzzles/out.
cd "$(dirname "$0")/../.." || exit 1
root=$PWD
parts=${*:-cable fitting choir}
sh ./gradlew -I tools/checks/run_lines.gradle runLines --console=plain > /tmp/puzzles_build.log 2>&1 || { echo "does not build"; exit 1; }
sh ./gradlew --stop > /dev/null 2>&1
work=$root/run-puzzles
mkdir -p "$work/out" "$work/server"
rm -rf "$work/server/world"
pids=""
trap 'kill $pids 2>/dev/null' EXIT; trap 'exit 1' INT TERM
echo "eula=true" > "$work/server/eula.txt"
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nview-distance=4\nsimulation-distance=4\nspawn-protection=0\ngamemode=survival\ndifficulty=peaceful\nserver-port=25597\nspawn-monsters=false\nspawn-animals=false\n' > "$work/server/server.properties"
rm -f "$work/console"; mkfifo "$work/console"
serve() { (cd "$work/server" && JVM="-Xmx1500m -Dhalcyon.shots=none" exec sh "$root/build/run_server.sh" < "$work/console" >> "$work/server.log" 2>&1) & server=$!; pids="$pids $server"; }
rm -f "$work/server.log"; serve
exec 3> "$work/console"
tell() { echo "$*" >&3; }
disp() { [ $1 = Ada ] && echo :83 || echo :84; }
enter() { # enter NAME: starts that game and waits until they are in
    before=$(grep -c "$1 joined the game" "$work/server.log")
    (cd "$work/$1" && DISPLAY=$(disp $1) LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LP_NUM_THREADS=2 ALSOFT_DRIVERS=null MALLOC_ARENA_MAX=2 JVM="-Xmx1500m -XX:+UseSerialGC" \
        exec sh "$root/build/run_client.sh" --username $1 --width 854 --height 480 --quickPlayMultiplayer localhost:25597 >> "$work/$1/game.log" 2>&1) & last=$!; pids="$pids $last"
    for i in $(seq 150); do [ "$(grep -c "$1 joined the game" "$work/server.log")" -gt $before ] && return; sleep 1; done
    echo "$1 did not get in"; tail -5 "$work/$1/game.log"; exit 1
}
for who in Ada Ben; do
    mkdir -p "$work/$who"; rm -f "$work/$who/game.log"
    printf 'version:3955\nrenderDistance:4\nsimulationDistance:5\nmaxFps:20\nenableVsync:false\nonboardAccessibility:false\npauseOnLostFocus:false\njoinedFirstServer:true\ntutorialStep:none\nskipMultiplayerWarning:true\nsoundCategory_master:0.0\ngraphicsMode:0\n' > "$work/$who/options.txt"
    Xvfb $(disp $who) -screen 0 854x480x24 > /dev/null 2>&1 & pids="$pids $!"
done
for i in $(seq 90); do grep -q 'Done (' "$work/server.log" && break; sleep 1; done
grep -q 'Done (' "$work/server.log" || { echo 'the server did not start'; tail -20 "$work/server.log"; exit 1; }
enter Ada; ada=$last; enter Ben; ben=$last
as() { w=$1; shift; tell "execute as $w at $w run $*"; }
click() { DISPLAY=$(disp $1) xdotool mousedown 3; sleep 0.15; DISPLAY=$(disp $1) xdotool mouseup 3; }
focus() { DISPLAY=$(disp $1) xdotool search --onlyvisible --name Minecraft windowfocus; }
bare() { focus $1; DISPLAY=$(disp $1) xdotool key F1; }
shot() { import -display $(disp $1) -window root "$work/out/$2.png"; }
both() { shot Ada $1_ada & shot Ben $1_ben; wait $!; }
count() { grep -c "$1" "$work/server.log"; }
await() { for i in $(seq ${3:-120}); do [ $(count "$1") -ge $2 ] && return; sleep 0.5; done; echo "NEVER: $1 ($2 times)"; }
stand() { w=$1; shift; as $w halcyon puzzle at $*; sleep 1.2; }
leave() { eval "kill \$$2"; await "$1 left the game" $(($(count "$1 left the game") + 1)); }
into() { # into ROOM: both of them, with the power on
    tell "say == $1"; as Ada halcyon annex go $1 0; as Ben halcyon annex go $1 0; sleep 12; as Ada halcyon annex power; sleep 3
}
down() { # down FLOOR [KEY]: at the doors first without what they want, then with it, and both ride
    tell "gamemode survival @a"
    as Ada halcyon annex go car $1; as Ben halcyon annex go car $1; sleep 1; as Ben 'execute rotated ~ 0 run tp @s ^ ^ ^-1.6'; sleep 7 # out of the way of her hand
    if [ -n "$2" ]; then click Ada; sleep 2; tell "say without $2"; shot Ada car$1_without; tell "give Ada halcyon:$2"; sleep 1; fi
    click Ada; sleep 36; shot Ben car$1_open
    as Ada halcyon annex go incar $1; as Ben halcyon annex go incar $1; sleep 1; as Ben 'execute rotated ~ 0 run tp @s ^ ^ ^-1.3'; sleep 2; shot Ada car$1_button
    click Ada; sleep 32
    tell "say rode from $1"; tell "data get entity Ada Dimension"; tell "data get entity Ben Dimension"; sleep 1
    tell "gamemode creative @a"
}
for c in "gamerule doMobSpawning false" "gamerule doDaylightCycle false" "gamerule keepInventory true" "effect give @a night_vision infinite 0 true" "gamemode creative @a"; do tell "$c"; done
bare Ada; bare Ben
# one ride first, or the lift knows of no week yet
tell "fill -8 199 -6 8 199 24 halcyon:annex_concrete"; tell "tp Ada 0.5 200 0.5 0 0"; sleep 2
as Ada halcyon lift; sleep 3; tell "tp Ada 0.5 200 17.5 -140 2"; sleep 3; click Ada; sleep 28

case " $parts " in *" cable "*)
into cable_room; tell "gamemode survival @a"
stand Ben .3 0 2 0 .6 0; click Ben; sleep 2; tell "kill Ben"; await "cable let go by Ben" 1; sleep 3; DISPLAY=$(disp Ben) xdotool mousemove 427 283 click 1; sleep 4; as Ben halcyon annex go cable_room 0; sleep 6 # dies with it in his hand
stand Ben 6 0 8 0 1 0; stand Ada .3 0 2 0 .6 0; click Ada; sleep 2; both c1_taken
as Ada halcyon puzzle auto right; sleep 4; both c2_drags; sleep 1
as Ada halcyon puzzle auto off; leave Ada ada; sleep 2; shot Ben c3_gone
stand Ben .3 0 2 0 .6 0; click Ben; sleep 2; as Ben halcyon puzzle auto right; await "CableEntity.*solved by Ben" 1; as Ben halcyon puzzle auto off; shot Ben c4_done
enter Ada; ada=$last; sleep 8; bare Ada; stand Ada 11.6 0 4 14 1.1 -.5; sleep 2; shot Ada c5_back
down 1
esac
case " $parts " in *" fitting "*)
into fitting_room; tell "gamemode survival @a"
stand Ada 0 0 1.5 0 .8 0; stand Ben 4 0 -.6 4 .8 -2; click Ben; sleep 1; click Ada; sleep 1.5; both f1_starts
as Ada halcyon puzzle auto wrong; stand Ben 12.8 0 -.6 14.4 1.3 -4; stand Ada 9 0 .8 7.5 1.4 -4; sleep 3; both f2_line
await "fitting refused" 1; both f3_refused
tell "damage Ada 100 minecraft:generic"; sleep 2; shot Ada f4_ada_down; as Ben halcyon puzzle auto right; await "FittingEntity.*solved by" 1; as Ben halcyon puzzle auto off
stand Ben 13.4 0 -1.9 14 1.6 -4; sleep 3; both f5_done; tell "kill Ada"; sleep 1; sleep 3; shot Ada f6_dead; DISPLAY=$(disp Ada) xdotool mousemove 427 283 click 1; sleep 5
tell "data get entity Ada Health"; tell "data get entity Ada Dimension"; as Ada halcyon annex go fitting_room 0; sleep 8
down 8 surgical_pass
esac
case " $parts " in *" choir "*)
into choir_room; tell "gamemode survival @a"
stand Ben .6 0 -3.6 0 1.5 -6; stand Ada 0 0 1.6 0 .7 0; click Ada; sleep 1; both h1_sings; sleep 3
stand Ada 2 0 -3 2 1.5 -6; click Ben; sleep .4; both h2_touch; as Ben halcyon puzzle auto wrong; await "choir grate hit" 1; both h3_grate; as Ben halcyon puzzle auto off
tell "say after the grate"; tell "data get entity Ada Health"; tell "data get entity Ben Health"; sleep 4
tell "effect give @a instant_health 1 5"; stand Ada 0 0 2.5 0 2 -6; as Ada halcyon puzzle auto right; await "choir round 1 right" 1; leave Ben ben; await "choir round 2 right" 1; as Ada halcyon puzzle auto off
tell stop; wait $server; kill $ada 2>/dev/null; sleep 1; n=$(count 'Done ('); serve; exec 3> "$work/console"; await 'Done (' $((n + 1)) 180
enter Ada; ada=$last; enter Ben; ben=$last; sleep 8; bare Ada; bare Ben; stand Ada 0 0 2.5 0 2 -6; stand Ben 3 0 2.5 0 2 -6; both h4_after_restart
as Ada halcyon puzzle auto right; await "ChoirEntity.*solved by" 1; sleep 1; both h5_amen; as Ada halcyon puzzle auto off
down 11 warden_keys
esac
tell stop; sleep 5
sed 's/\x1b\[[0-9;]*m//g' "$work/server.log" | grep -E '\[Server\]|entity data|CHECK (puzzle|cable|fitting|choir|task)|goes from|moves|ERROR|Exception|No entity|left the game|joined the|Unknown|Incorrect' | sed 's/.*INFO\] *//; s/minecraft://g' | cut -c1-200
grep -hE '(WARN|ERROR)\].*halcyon|Exception' "$work"/*/game.log "$work/server.log" | grep -v "Error loading class\|ShaderInstance" | sort | uniq -c | head
