#!/bin/zsh
# usage: run.sh <tools> <prose> <proseEffort|-> <toolsEffort|-> <outname>
S=/private/tmp/claude-501/s/955573146881/scratchpad
W=/Users/0xhampton/Projects/emberdelve/.claude/worktrees/prose-bench/server
cd $W
exec nice -n 10 ~/.sdkman/candidates/java/25.0.2-open/bin/java -cp "$W/src/main/resources:$(cat $S/cp.txt | tr -d '\n')" dm.Bench "$1" "$2" "$3" "$4" "$S/results/$5.json"
