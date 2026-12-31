#!/bin/sh
# Runs a check whose "hold KEY down|up" lines need real keys. Needs xvfb and xdotool. Usage: sh tools/checks/keys.sh SCRIPT RUN_FOLDER
cd "$(dirname "$0")/../.." || exit 1
work=$(mktemp -d); screen=${SCREEN:-91}; : > "$work/game.log"
tail -n +1 -F "$work/game.log" 2>/dev/null | sed -un 's/.*CHECK hold \([a-z]*\) \([a-z]*\).*/\1 \2/p' | while read -r key way; do
    XAUTHORITY="$work/auth" DISPLAY=:$screen xdotool search --onlyvisible --name Minecraft windowfocus "key$way" "$key"
done &
LP_NUM_THREADS=2 LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe ALSOFT_DRIVERS=null timeout 280 xvfb-run -n $screen -f "$work/auth" -s "-screen 0 1600x900x24" \
    sh ./gradlew runClient "-Pshots=$PWD/$1" "-PshotsDir=$2" --console=plain > "$work/game.log" 2>&1
grep CHECK "$work/game.log" | grep -v "heard"
pkill -P $$ tail
