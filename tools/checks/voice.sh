#!/bin/sh
# Plays recorded speech into a made-up microphone while the game runs voice.txt, so the whole way from the
# microphone through Simple Voice Chat to the creatures is checked. Linux only.
# Needs pulseaudio, pulseaudio-utils, espeak-ng, ffmpeg, xdotool and xvfb. Usage: sh tools/checks/voice.sh [script]
# AGC=false turns off the voice chat's automatic gain, which otherwise makes a shout as loud as plain talk.
cd "$(dirname "$0")/../.." || exit 1
script=${1:-$PWD/tools/checks/voice.txt}
work=$(mktemp -d)
screen=${SCREEN:-90}
log=$work/game.log
espeak-ng -v en-us -s 150 -w "$work/raw.wav" "Hello? Is anybody down here? I heard something moving."
level() { ffmpeg -loglevel error -y -i "$work/raw.wav" -af "loudnorm=I=$2:TP=-1:LRA=5" -ar 48000 -ac 1 "$work/$1.wav"; }
level quiet -42
level normal -26
level shout -12
ffmpeg -loglevel error -y -f lavfi -i "anoisesrc=color=pink:amplitude=0.004:duration=5" -ar 48000 -ac 1 "$work/hiss.wav"

export PULSE_RUNTIME_PATH="$work/pulse"
mkdir -p "$PULSE_RUNTIME_PATH"
pulseaudio -n --daemonize=no --exit-idle-time=-1 --use-pid-file=no \
    -L "module-native-protocol-unix" -L "module-null-sink sink_name=speakers" -L "module-null-sink sink_name=mic rate=48000" 2>"$work/pulse.log" &
pulse=$!
sleep 2
pactl set-default-sink speakers
pactl set-default-source mic.monitor

mkdir -p run-shots/config/voicechat
printf 'version:3955\nrenderDistance:5\nsimulationDistance:5\nmaxFps:60\nenableVsync:false\nonboardAccessibility:false\nkey_key.whisper:key.keyboard.j\n' > run-shots/options.txt
printf 'config_version=1\nonboarding_finished=true\nmuted=false\nmicrophone_activation_type=VOICE\nautomatic_gain_control=%s\n' "${AGC:-true}" > run-shots/config/voicechat/voicechat-client.properties

: > "$log"
tail -n +1 -F "$log" 2>/dev/null | sed -un 's/.*CHECK say \([a-z]*\).*/\1/p' | while read -r what; do paplay -d mic "$work/$what.wav" & done &
tail -n +1 -F "$log" 2>/dev/null | sed -un 's/.*CHECK hold \([a-z]*\) \([a-z]*\).*/\1 \2/p' | while read -r key way; do
    XAUTHORITY="$work/auth" DISPLAY=:$screen xdotool search --onlyvisible --name Minecraft windowfocus "key$way" "$key"
done &
LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe ALSOFT_DRIVERS=pulse timeout 280 xvfb-run -n $screen -f "$work/auth" -s "-screen 0 1600x900x24" \
    sh ./gradlew runClient -Pvoice "-Pshots=$script" --console=plain > "$log" 2>&1
kill $pulse
grep -E 'CHECK|voicechat.*(WARN|ERROR|microphone)|Exception' "$log"
echo "Whole log: $log"
pkill -P $$ tail
