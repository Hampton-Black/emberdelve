#!/bin/zsh
S=/private/tmp/claude-501/s/955573146881/scratchpad
one() { $S/run.sh claude-haiku-5-5 $1 - none $2 > $S/results/$2.out 2> $S/results/$2.log }
( one venice-uncensored-role-play P_vrp_1; one venice-uncensored-role-play P_vrp_2; one venice-uncensored-role-play P_vrp_3 ) &
( one venice-uncensored-1-2 P_vu12_1; one venice-uncensored-1-2 P_vu12_2; one venice-uncensored-1-2 P_vu12_3 ) &
wait; echo ALLDONE
