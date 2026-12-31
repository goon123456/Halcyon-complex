#!/bin/sh
# Three people on a real server, two of them with radios and microphones that speech is played into. What each of them hears is recorded and
# measured, so the whole way from one microphone to the other person's ears is checked. Linux only, about four minutes, 14 GB.
# Ada only talks while a key is held (push to talk, with no key set for it), Ben's voice chat listens all the time, Cal has no radio.
# With less memory (each game takes over 4 GB): PLAYERS="Ada Ben" sh tools/checks/radio.sh leaves out Cal, who only listens in.
# Needs what voice.sh needs, imagemagick, and numpy. Usage: sh tools/checks/radio.sh. Recordings and pictures go to run-radio/out.
cd "$(dirname "$0")/../.." || exit 1
root=$PWD
sh ./gradlew -I tools/checks/run_lines.gradle runLines -Pvoice --console=plain > /dev/null 2>&1 || { echo "does not build"; exit 1; }
sh ./gradlew --stop > /dev/null 2>&1 # three games need the memory
work=$root/run-radio
mkdir -p "$work/out" "$work/server"
rm -f "$work"/out/*
rm -rf "$work/server/world"
pids=""
trap 'kill $pids 2>/dev/null; pkill -f "$work"' EXIT; trap 'exit 1' INT TERM

espeak-ng -v en-us -s 150 -w "$work/raw.wav" "Hello? Is anybody down here? I heard something moving. Come and get me out."
ffmpeg -loglevel error -y -i "$work/raw.wav" -af "loudnorm=I=-20:TP=-1:LRA=5" -ar 48000 -ac 1 "$work/say.wav"

echo "eula=true" > "$work/server/eula.txt"
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nview-distance=4\nsimulation-distance=4\nspawn-protection=0\ngamemode=survival\ndifficulty=normal\nserver-port=25599\nspawn-monsters=false\nspawn-animals=false\n' > "$work/server/server.properties"
rm -f "$work/console"; mkfifo "$work/console"
(cd "$work/server" && JVM="-Xmx1g -Dhalcyon.radio.log=true" exec sh "$root/build/run_server.sh" < "$work/console" > "$work/server.log" 2>&1) & pids="$pids $!"
exec 3> "$work/console"
tell() { echo "$*" >&3; }

all=${PLAYERS:-Ada Ben Cal}
many=$(echo $all | wc -w)
n=0
for who in $all; do
    n=$((n+1)); home=$work/$who
    mkdir -p "$home/config/voicechat" "$home/pulse"
    printf 'version:3955\nrenderDistance:3\nsimulationDistance:5\nmaxFps:12\nenableVsync:false\nonboardAccessibility:false\npauseOnLostFocus:false\njoinedFirstServer:true\ntutorialStep:none\nskipMultiplayerWarning:true\nsoundCategory_master:0.0\ngraphicsMode:0\n' > "$home/options.txt"
    kind=VOICE; [ $who = Ada ] && kind=PTT
    printf 'config_version=1\nonboarding_finished=true\nmuted=%s\nmicrophone_activation_type=%s\n' "$([ $who = Cal ] && echo true || echo false)" $kind > "$home/config/voicechat/voicechat-client.properties"
    XDG_RUNTIME_DIR=$home/pulse PULSE_RUNTIME_PATH=$home/pulse pulseaudio -n --daemonize=no --exit-idle-time=-1 --use-pid-file=no \
        -L "module-native-protocol-unix socket=$home/pulse/native" -L "module-null-sink sink_name=speakers" -L "module-null-sink sink_name=mic rate=48000" 2> "$home/pulse.log" & pids="$pids $!"
    Xvfb :7$n -screen 0 854x480x24 > /dev/null 2>&1 & pids="$pids $!"
done
sleep 2
n=0
for who in $all; do
    n=$((n+1)); home=$work/$who; export PULSE_SERVER=unix:$home/pulse/native
    pactl set-default-sink speakers; pactl set-default-source mic.monitor
done
for i in $(seq 90); do grep -q 'Done (' "$work/server.log" && break; grep -q 'Exception in thread "main"' "$work/server.log" && break; sleep 1; done
grep -q 'Done (' "$work/server.log" || { echo 'the server did not start'; tail -20 "$work/server.log"; exit 1; }
n=0
for who in $all; do
    n=$((n+1)); home=$work/$who
    (cd "$home" && PULSE_SERVER=unix:$home/pulse/native DISPLAY=:7$n LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LP_NUM_THREADS=1 ALSOFT_DRIVERS=pulse MALLOC_ARENA_MAX=2 JVM="-Xmx1300m -XX:+UseSerialGC" \
        exec sh "$root/build/run_client.sh" --username $who --width 854 --height 480 --quickPlayMultiplayer localhost:25599 > "$home/game.log" 2>&1) & pids="$pids $!"
    for i in $(seq 90); do grep -q "$who joined the game" "$work/server.log" && break; grep -q "Exception in thread" "$home/game.log" && break; sleep 1; done   # one at a time: starting takes the most memory
done
for i in $(seq 200); do [ "$(grep -c 'joined the game' "$work/server.log")" -ge $many ] && break; grep -q 'Exception in thread "main"' "$work"/*/game.log && break; sleep 1; done
[ "$(grep -c 'joined the game' "$work/server.log")" -ge $many ] || { echo 'not everybody got in'; exit 1; }
grep 'joined the game' "$work/server.log" | sed 's/.*: //'

for c in "gamerule sendCommandFeedback false" "gamerule doMobSpawning false" "gamerule doDaylightCycle false" "time set 18000" "difficulty normal" "effect give @a minecraft:resistance infinite 5 true" "effect give @a minecraft:saturation infinite 5 true" \
    "tp Ada 0 -60 0 0 0" "tp Ben 700 -60 0 0 0" "tp Cal 706 -60 0 90 0" "item replace entity Ada hotbar.8 with halcyon:radio[halcyon:lit=true,halcyon:channel=3]" "item replace entity Ben weapon.mainhand with halcyon:radio[halcyon:lit=true,halcyon:channel=3]"; do tell "$c"; done
sleep 14

server() { echo unix:$work/$1/pulse/native; }
key() { case $1 in Ada) d=:71;; Ben) d=:72;; *) d=:73;; esac; DISPLAY=$d xdotool search --onlyvisible --name Minecraft windowfocus "key$2" grave; }
# part NAME WHO [key]: that person says it, holding the key or not, while everybody's ears are recorded
part() {
    tell "say part $1"
    for who in $all; do PULSE_SERVER=$(server $who) timeout 7 parec -d speakers.monitor --rate=48000 --channels=1 --format=s16le > "$work/out/$1-$who.raw" & done
    [ -n "$3" ] && key $2 down
    sleep 0.6
    PULSE_SERVER=$(server $2) paplay -d mic "$work/say.wav" &
    sleep 3
    if [ -n "$4" ]; then for d in $(seq $many); do DISPLAY=:7$d import -window root "$work/out/$1-$d.png"; done; fi
    sleep 2.4
    [ -n "$3" ] && key $2 up
    sleep 1.6
}
part ada_key Ada key pictures
part ada_no_key Ada
part ben_no_key Ben
part ben_key Ben key
tell "item replace entity Ben weapon.mainhand with halcyon:radio[halcyon:lit=true,halcyon:channel=4]"; sleep 1
part other_channel Ada key
tell "item replace entity Ben weapon.mainhand with halcyon:radio[halcyon:lit=true,halcyon:channel=3]"
tell "tp Ben 1850 -60 0"; sleep 5
part very_far Ada key
tell "tp Ben 2100 -60 0"; sleep 5
part too_far Ada key
below() { tell "execute in halcyon:annex_$2 run forceload add 0 0"; tell "execute in halcyon:annex_$2 run tp $1 0 250 0"; sleep 3; tell "execute in halcyon:annex_$2 run fill -3 249 -3 3 249 3 stone"; tell "execute in halcyon:annex_$2 run tp $1 0 250 0"; sleep 4; }
below Ben 3
part in_the_annex Ada key
below Ada 4
part next_floor Ada key
below Ada 9
part far_floor Ada key
tell "execute in minecraft:overworld run tp Ada 0 -60 0 0 0"; tell "execute in minecraft:overworld run tp Ben 700 -60 0"
# a creature in a closed box, where it can hear and not see. It turns to a radio that talks behind it
tell "tp Ben 700 -60 0"; sleep 4
tell "fill 696 -60 5 704 -56 13 minecraft:stone hollow"; tell "summon halcyon:inkhound 700 -59 8 {Rotation:[0f,0f]}"; sleep 4
tell "say before"; tell "execute as @e[type=halcyon:inkhound] run data get entity @s Rotation"; tell "execute as @e[type=halcyon:inkhound] run data get entity @s Pos"; sleep 1
part creature Ada key
tell "say after"; tell "execute as @e[type=halcyon:inkhound] run data get entity @s Rotation"; tell "execute as @e[type=halcyon:inkhound] run data get entity @s Pos"; sleep 1
for who in $all; do grep -q "$who left the game\|$who lost connection" "$work/server.log" && echo "$who's game died, so this run says nothing"; done
tell stop
sleep 3
grep -E 'part |CHECK|Unknown|entity data|before|after|ERROR|Exception' "$work/server.log" | sed 's/.*INFO\] *//' | cut -c1-200
grep -hE '(WARN|ERROR)\].*(voicechat|halcyon)|Exception' "$work"/*/game.log | grep -v "Error loading class\|ShaderInstance" | head
python3 - "$work" $all <<'P'
import sys, glob, os, numpy as np
work = sys.argv[1]
for part in ("ada_key", "ada_no_key", "ben_no_key", "ben_key", "other_channel", "very_far", "too_far", "in_the_annex", "next_floor", "far_floor", "creature"):
    line = f"{part:14}"
    for who in sys.argv[2:]:
        s = np.fromfile(f"{work}/out/{part}-{who}.raw", "<i2")/32768; f = np.abs(np.fft.rfft(s))**2; hz = np.fft.rfftfreq(len(s), 1/48000)
        low, mid, high = (f[(hz >= a) & (hz < b)].sum() for a, b in ((60, 250), (400, 2900), (4500, 12000)))
        loud = 10*np.log10((s**2).mean()+1e-12); line += f"  {who} {loud:6.1f} dB" + (f" (lows {10*np.log10(low/mid+1e-9):4.0f}, highs {10*np.log10(high/mid+1e-9):4.0f})" if loud > -70 else " (nothing)")
    print(line)
P
