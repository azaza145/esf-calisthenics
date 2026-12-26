#!/usr/bin/env bash
# Only for one comparison, not to be merged: main and this branch, in turns on one machine.
for i in 1 2 3; do
  python3 .github/scripts/athlete3d.py "turn${i}_main" release-apk/main.apk quick
  python3 .github/scripts/athlete3d.py "turn${i}_next" release-apk/app-release-test.apk quick
done
