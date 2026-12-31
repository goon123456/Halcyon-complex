#!/bin/sh
# Two people on a real server, on the floor of the trials: Ben sees Ada go under with her armour on, she leaves the game with the thing on her head and
# comes back, he leaves in the middle of the gas and comes back, he frees her with a key, the server starts again, and a week goes by. What was taken off
# them has to be there at the end. Linux only, about seven minutes, 12 GB. Needs Xvfb, xdotool and imagemagick.
# Usage: sh tools/checks/trials.sh. Pictures go to run-trials/out.
cd "$(dirname "$0")/../.." || exit 1
root=$PWD
sh ./gradlew -I tools/checks/run_lines.gradle runLines --console=plain > /tmp/trials_build.log 2>&1 || { echo "does not build"; exit 1; }
sh ./gradlew --stop > /dev/null 2>&1
work=$root/run-trials
mkdir -p "$work/out" "$work/server"
rm -f "$work"/out/*
rm -rf "$work/server/world"
pids=""
trap 'kill $pids 2>/dev/null' EXIT; trap 'exit 1' INT TERM
echo "eula=true" > "$work/server/eula.txt"
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nview-distance=4\nsimulation-distance=4\nspawn-protection=0\ngamemode=survival\ndifficulty=normal\nserver-port=25597\nspawn-monsters=false\nspawn-animals=false\n' > "$work/server/server.properties"
rm -f "$work/console"; mkfifo "$work/console"
serve() { (cd "$work/server" && JVM="-Xmx1500m -Dhalcyon.shots=none" exec sh "$root/build/run_server.sh" < "$work/console" >> "$work/server.log" 2>&1) & server=$!; pids="$pids $server"; }
rm -f "$work/server.log"; serve
exec 3> "$work/console"
tell() { echo "$*" >&3; }
disp() { [ $1 = Ada ] && echo :83 || echo :84; }
enter() { # enter NAME: starts that game and waits until they are in
    before=$(grep -c "$1 joined the game" "$work/server.log")
    (cd "$work/$1" && DISPLAY=$(disp $1) LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LP_NUM_THREADS=2 ALSOFT_DRIVERS=null MALLOC_ARENA_MAX=2 JVM="-Xmx1500m -XX:+UseSerialGC" \
        exec sh "$root/build/run_client.sh" --username $1 --width 854 --height 480 --quickPlayMultiplayer localhost:25597 > "$work/$1/game.log" 2>&1) & last=$!; pids="$pids $last"
    for i in $(seq 120); do [ "$(grep -c "$1 joined the game" "$work/server.log")" -gt $before ] && return; sleep 1; done
    echo "$1 did not get in"; tail -5 "$work/$1/game.log"; exit 1
}
for who in Ada Ben; do
    mkdir -p "$work/$who"
    printf 'version:3955\nrenderDistance:3\nsimulationDistance:5\nmaxFps:20\nenableVsync:false\nonboardAccessibility:false\npauseOnLostFocus:false\njoinedFirstServer:true\ntutorialStep:none\nskipMultiplayerWarning:true\nsoundCategory_master:0.0\ngraphicsMode:0\n' > "$work/$who/options.txt"
    Xvfb $(disp $who) -screen 0 854x480x24 > /dev/null 2>&1 & pids="$pids $!"
done
for i in $(seq 90); do grep -q 'Done (' "$work/server.log" && break; sleep 1; done
grep -q 'Done (' "$work/server.log" || { echo 'the server did not start'; tail -20 "$work/server.log"; exit 1; }
enter Ada; ada=$last; enter Ben; ben=$last
as() { w=$1; shift; tell "execute as $w at $w run $*"; }
key() { DISPLAY=$(disp $1) xdotool key$2 $3; }
click() { DISPLAY=$(disp $1) xdotool mousedown $2; sleep 0.15; DISPLAY=$(disp $1) xdotool mouseup $2; }
focus() { DISPLAY=$(disp $1) xdotool search --onlyvisible --name Minecraft windowfocus; }
shot() { import -display $(disp $1) -window root "$work/out/$2.png"; }
state() { tell "say $1"; as Ada halcyon trial; as Ben halcyon trial; tell "data get entity Ada Inventory"; tell "data get entity Ben Inventory"; sleep 1; }
await() { for i in $(seq ${3:-60}); do [ $(grep -c "$1" "$work/server.log") -ge $2 ] && return; sleep 0.5; done; echo "never: $1"; }
for c in "gamerule doMobSpawning false" "gamerule doDaylightCycle false" "gamerule keepInventory false" "difficulty peaceful" "gamemode creative Ada" "gamemode creative Ben"; do tell "$c"; done
ride() { focus Ada; click Ada 3; sleep 28; tell "say ride $1"; tell "data get entity Ada Pos"; tell "data get entity Ada Dimension"; } # Ada, by the panel of the car she stands in
# one ride first, or the lift knows of no week yet
for c in "fill -8 199 -6 8 199 24 halcyon:annex_concrete" "tp Ada 0.5 200 0.5 0 0"; do tell "$c"; done; sleep 2
as Ada halcyon lift; sleep 3; tell "tp Ada 0.5 200 17.5 -140 2"; sleep 3; ride down
as Ada halcyon annex go arrival 12; as Ben halcyon annex go arrival 12
sleep 14
for w in Ada Ben; do
    for c in "armor.head with iron_helmet" "armor.chest with iron_chestplate[custom_name='\"$w\"']" "armor.legs with iron_leggings" "armor.feet with iron_boots" "weapon.offhand with torch 12" "hotbar.3 with diamond 5" "inventory.7 with bread 9"; do tell "item replace entity $w $c"; done
done
focus Ada; focus Ben; key Ada '' F1; key Ben '' F1
as Ben halcyon trial goto 27 18.5; tell "effect give Ben night_vision 999 0 true"; sleep 1; as Ben 'tp @s ~ ~ ~ 140 12'
as Ada halcyon trial goto 24.5 14.8; sleep 1; state before
tell "gamemode survival Ada"; sleep 5; shot Ben gas_ben; sleep 1.6; shot Ben gas2_ben; sleep 1.8; shot Ben down_ben; shot Ada down_ada
await "Ada is under" 1; sleep 11; tell "execute at Ada run tp Ben ^ ^ ^1.7 facing entity Ada feet"; sleep 1.5; shot Ben trap_ben; shot Ada trap_ada
state awake
kill $ada; await "Ada left the game" 1; enter Ada; ada=$last; sleep 8; focus Ada; key Ada '' F1
state ada_is_back; shot Ada back_ada
as Ada halcyon trial clock 6000
as Ben halcyon trial goto 24.5 14.8; sleep 1; tell "gamemode survival Ben"; sleep 4
kill $ben; await "Ben left the game" 1; enter Ben; ben=$last; sleep 8; focus Ben; key Ben '' F1
await "Ben is under" 1; sleep 11; state both
tell "give Ben halcyon:trap_key"; as Ben halcyon trial clock 0; tell "execute at Ada run tp Ben ^ ^ ^1.7 facing entity Ada feet"; sleep 1; shot Ben key_ben
DISPLAY=$(disp Ben) xdotool mousedown 3; sleep 3; DISPLAY=$(disp Ben) xdotool mouseup 3; sleep 1
state freed
tell stop; wait $server; kill $ada $ben 2>/dev/null; sleep 1
n=$(grep -c 'Done (' "$work/server.log"); serve; exec 3> "$work/console"
for i in $(seq 90); do [ $(grep -c 'Done (' "$work/server.log") -gt $n ] && break; sleep 1; done
enter Ada; ada=$last; enter Ben; ben=$last; sleep 8
state after_restart
tell "gamemode creative Ada"; tell "gamemode creative Ben"; tell "execute in overworld run tp Ben 6.5 200 0.5"
tell "execute in halcyon:annex_0 run tp Ada 8.5 100 8.5 -140 2"; sleep 5; ride up
as Ada halcyon annex days 8; sleep 3; state week_over
tell "tp Ada 0.5 200 17.5 -140 2"; sleep 2; ride down_again
state new_layout
tell stop; sleep 4
sed -n '/\] before$/,$p' "$work/server.log" | grep -E '\[Server\]|entity data|CHECK tri|new layout|ERROR|Exception|No entity|left the game|joined the|stacks' | sed 's/.*INFO\] *//; s/minecraft://g' | cut -c1-420
grep -hE '(WARN|ERROR)\].*halcyon|Exception' "$work"/*/game.log "$work/server.log" | grep -v "Error loading class\|ShaderInstance" | sort | uniq -c | head
