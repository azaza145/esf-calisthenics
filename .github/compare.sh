#!/usr/bin/env bash
# Only for one comparison, not to be merged.
new=release-apk/app-release-test.apk; old=release-apk/before.apk; run="python3 .github/scripts/athlete3d.py"
case $1 in
  after) $run after $new;;
  before) $run before $old;;
  turns) for i in 1 2 3; do $run turn${i}_before $old quick; $run turn${i}_after $new quick; done;;
esac
