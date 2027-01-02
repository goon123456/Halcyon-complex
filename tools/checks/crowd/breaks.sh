#!/bin/bash
# breaks.sh JAR [all|WHICH-WHICH..][-WAY-WAY..]: everything that holds somebody, broken off in every way there is (/tp, another world, leaving, a server that stops or crashes, a death, game modes). See crowd.sh and src/crowd/Breaks.java.
export PORT=25713 HEAP=${HEAP:-3g} VD=4 SD=4 PRE="gamerule doMobSpawning false" WHICH=${2:-all}
POST='t gamerule keepInventory true; t gamerule doImmediateRespawn false; t crowd clear; sleep 2; t tick rate ${RATE:-400}; t crowd breaks $WHICH; for i in $(seq ${LONG:-5400}); do sleep 1; grep -q "BREAKS done" srv.log && break; done' "$(dirname "$0")/crowd.sh" breaks "$1" top 1 1 1 > /tmp/breaks.out
grep "BREAKS" /tmp/crowd/runs/breaks/srv.log | sed 's/.*BREAKS/BREAKS/'
grep -E "ERROR|Exception" /tmp/crowd/runs/breaks/srv.log | grep -v BREAKS | sort | uniq -c | sort -rn | head -12 | cut -c1-250
