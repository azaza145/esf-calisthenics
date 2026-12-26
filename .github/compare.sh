#!/usr/bin/env bash
# Only for one comparison, not to be merged: main, this branch, and this branch with the faster haircuts, in turns on one machine.
for i in 1 2 3; do
  python3 .github/scripts/athlete3d.py "turn${i}_main" release-apk/main.apk quick
  python3 .github/scripts/athlete3d.py "turn${i}_new" release-apk/app-release-test.apk quick
  python3 .github/scripts/athlete3d.py "turn${i}_next" release-apk/next.apk quick
done
