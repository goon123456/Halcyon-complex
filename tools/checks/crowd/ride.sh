#!/bin/bash
# ride.sh JAR: 33 at one lift together, 33 on the trials floor, then 33 on every floor as the reactor goes. See crowd.sh.
export PORT=25711
POST='
t crowd clear; sleep 2; t crowd add 33 top; sleep 16; t crowd ride; sleep 3; t crowd where; t crowd reset; t crowd push; 
for i in $(seq 9); do sleep 4; t crowd where; done; t crowd report ride; t crowd loose; sleep 1
t crowd clear; sleep 3; t crowd add 33 floor12; sleep 25; t crowd where; t crowd report trials; 
t crowd clear; sleep 3; t crowd add 33 all25; sleep 25; t crowd reset; t execute as @r at @s run halcyon ending overload 40; for i in $(seq 8); do sleep 8; t crowd where; done; t crowd report ending; sleep 2
' "$(dirname "$0")/crowd.sh" ride $1 all25 1 8 2
grep -E "Lift 0|reactor|underground|TURNING|Took|ESCAPED" /tmp/crowd/runs/ride/srv.log | sed 's/.*INFO\]//' | sort | uniq -c | sort -rn | head -20 | cut -c1-200
