#!/bin/zsh
S=/private/tmp/claude-501/s/955573146881/scratchpad
one() { $S/run.sh claude-haiku-5-5 $1 $2 none $3 > $S/results/$3.out 2> $S/results/$3.log }
( one deepseek-v4-1-flash-1214 low P_ds1214_1; one deepseek-v4-1-flash-1214 low P_ds1214_2; one deepseek-v4-1-flash-1214 low P_ds1214_3; one deepseek-v4-1-flash-1017-uncensored low P_ds1017_1 ) &
( one claude-opus-5-5 low P_opus55_1; one claude-opus-5-5 low P_opus55_2; one claude-opus-5-5 low P_opus55_3; one deepseek-v4-1-flash-1017-uncensored low P_ds1017_2 ) &
wait; echo ALLDONE
