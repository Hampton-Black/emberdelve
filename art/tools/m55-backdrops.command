#!/bin/zsh
set -e
cd "${0:A:h}/../.."
exec python3 art/tools/preview_backdrops.py "$@"
