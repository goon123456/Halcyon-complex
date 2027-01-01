#!/bin/bash
# share.sh JAR: whether nobody can spoil a shared Annex for the others: key items go back, the reactor needs most of them, the car stays. See crowd.sh.
export PORT=25712 PRE="gamerule doMobSpawning false"
POST='t crowd share; for i in $(seq 40); do sleep 1; grep -q "SHARE done" srv.log && break; done' "$(dirname "$0")/crowd.sh" share "$1" floor6 6 8 1 > /dev/null
grep "SHARE" /tmp/crowd/runs/share/srv.log | sed 's/.*SHARE/SHARE/'; echo "wrong: $(grep -c "SHARE WRONG" /tmp/crowd/runs/share/srv.log)"
grep -E "ERROR|Exception" /tmp/crowd/runs/share/srv.log | head -8 | cut -c1-250
