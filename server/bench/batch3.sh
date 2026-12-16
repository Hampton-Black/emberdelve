#!/bin/zsh
S=/private/tmp/claude-501/s/955573146881/scratchpad
one() { $S/run.sh claude-haiku-5-5 $1 $2 none $3 > $S/results/$3.out 2> $S/results/$3.log }
( for i in 1 2 3; do one obliteratus-kimi-k3-1-pro low P_kimi_$i; done; for i in 1 2 3; do one glm-5-3-flash-uncensored low P_glmflash_$i; done ) &
( for i in 1 2 3; do one grok-4-7 low P_grok_$i; done; for i in 1 2 3; do one z-ai-glm-5-3 - P_glm53_$i; done ) &
wait; echo ALLDONE
