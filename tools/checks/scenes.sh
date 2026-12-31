#!/bin/sh
# Two people on a real server with the scenes of the bosses: both see them, one comes in halfway, one lies on the floor, and one leaves in the middle.
# Linux only, about four minutes, 12 GB. Needs Xvfb, xdotool and imagemagick. Usage: sh tools/checks/scenes.sh. Pictures go to run-scenes/out.
cd "$(dirname "$0")/../.." || exit 1
root=$PWD
sh ./gradlew -I tools/checks/run_lines.gradle runLines --console=plain > /tmp/scenes_build.log 2>&1 || { echo "does not build"; exit 1; }
sh ./gradlew --stop > /dev/null 2>&1
work=$root/run-scenes
mkdir -p "$work/out" "$work/server"
rm -f "$work"/out/*
rm -rf "$work/server/world"
pids=""
trap 'kill $pids 2>/dev/null' EXIT; trap 'exit 1' INT TERM
echo "eula=true" > "$work/server/eula.txt"
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nview-distance=4\nsimulation-distance=4\nspawn-protection=0\ngamemode=survival\ndifficulty=normal\nserver-port=25598\nspawn-monsters=false\nspawn-animals=false\n' > "$work/server/server.properties"
rm -f "$work/console"; mkfifo "$work/console"
(cd "$work/server" && JVM="-Xmx1g" exec sh "$root/build/run_server.sh" < "$work/console" > "$work/server.log" 2>&1) & pids="$pids $!"
exec 3> "$work/console"
tell() { echo "$*" >&3; }
disp() { [ $1 = Ada ] && echo :81 || echo :82; }
enter() { # enter NAME: starts that game and waits until they are in
    before=$(grep -c "$1 joined the game" "$work/server.log")
    (cd "$work/$1" && DISPLAY=$(disp $1) LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LP_NUM_THREADS=2 ALSOFT_DRIVERS=null MALLOC_ARENA_MAX=2 JVM="-Xmx1500m -XX:+UseSerialGC" \
        exec sh "$root/build/run_client.sh" --username $1 --width 854 --height 480 --quickPlayMultiplayer localhost:25598 > "$work/$1/game.log" 2>&1) & last=$!; pids="$pids $last"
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
enter Ada; enter Ben; ben=$last
shot() { import -display $(disp $1) -window root "$work/out/$2.png" & }
both() { shot Ada $1_ada; shot Ben $1_ben; }
hp() { tell "say $1"; for w in Ada Ben; do tell "data get entity $w Health"; tell "data get entity $w Pos"; done; }
kills() { tell "damage @e[type=halcyon:$1,limit=1,sort=nearest] 100000 minecraft:player_attack by $2"; }
for c in "gamerule doMobSpawning false" "gamerule naturalRegeneration false" "gamerule doDaylightCycle false" "time set 6000" "forceload add -32 -32 32 63" \
    "fill -15 -61 -7 15 -48 23 deepslate_tiles" "fill -14 -60 -6 14 -49 22 air" "fill -14 -60 -6 14 -49 22 light[level=15] replace air" "fill 24 -60 -4 28 -55 0 glass hollow" \
    "item replace entity Ada armor.chest with iron_chestplate" "item replace entity Ben armor.head with diamond_helmet" "tp Ada -3 -60 -5 0 0" "tp Ben 26 -59 -2 0 0"; do tell "$c"; done
sleep 12
tell "say 1 the intro, and Ben comes in halfway"
tell "summon halcyon:litter 0 -60 10 {Rotation:[180f,0f]}"; sleep 2.5
tell "tp Ada -2 -60 -3.5 0 0"; sleep 1.8; tell "tp Ben 2 -60 -4 0 0"; sleep 1; both intro1; sleep 1; both intro2; sleep 1.6
hp after_intro
tell "gamemode creative Ada"; tell "gamemode creative Ben"; sleep 3
tell "say 2 Ben finishes it, Ada watches"
tell "gamemode survival Ada"; tell "gamemode survival Ben"; kills litter Ben
sleep 1.9; both kill1; sleep 1; both kill2; sleep 1.2; both kill3; sleep 1.6; both kill4; sleep 4
hp after_kill
tell "kill @e[type=!player]"; tell "tp Ada 26 -59 -2 0 0"; tell "tp Ben 0 -60 -2 0 0"; sleep 1
tell "say 3 Ada finds him on the floor, and comes in halfway"
tell "summon halcyon:long_man 0 -60 6 {Rotation:[180f,0f],Loose:1b,Long:8.5f,Breaks:4,NoAI:1b}"; sleep 2; kills long_man Ben; sleep 1.6
tell "tp Ada 3 -60 -3 0 0"; sleep 1.2; both late1; sleep 1.2; both late2; sleep 4
hp after_late
tell "kill @e[type=!player]"; sleep 1
tell "say 4 Ada is down while Ben finishes the next one, with somebody after her"
tell "tp Ada 5 -60 0 0 0"; sleep 1; tell "damage Ada 100 minecraft:generic"; sleep 2; tell "data get entity Ada neoforge:attachments"
tell "summon halcyon:ward 0 -60 9 {Rotation:[180f,0f],Up:1b,Health:100f}"; sleep 1.5; tell "summon halcyon:inkhound 6 -60 6"; kills ward Ben; sleep 2.2; both down1; sleep 2; both down2; sleep 4
tell "data get entity Ada neoforge:attachments"; hp after_down
tell "halcyon up Ada"; tell "kill @e[type=!player]"; sleep 2
tell "say 5 Ben leaves in the middle of it"
tell "summon halcyon:molt 0 -60 9 {Rotation:[180f,0f],Stage:3,Hidden:0b,NoAI:1b}"; sleep 2; kills molt Ben; sleep 2.4; kill $ben; sleep 1.5; shot Ada left_ada; sleep 2; shot Ada left_ada2
tell "data get entity @e[type=halcyon:molt,limit=1] Health"; hp after_leaving
tell "damage Ada 1 minecraft:generic"; sleep 2; tell "data get entity Ada Health"; sleep 1
tell stop; sleep 4
grep -E '\[Server\]|entity data|SHOWING|ERROR|Exception|died|was |No entity' "$work/server.log" | sed 's/.*INFO\] *//' | cut -c1-330
grep -hE '(WARN|ERROR)\].*halcyon|Exception' "$work"/*/game.log "$work/server.log" | grep -v "Error loading class\|ShaderInstance" | sort | uniq -c | head
