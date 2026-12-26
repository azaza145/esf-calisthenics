#!/usr/bin/env bash
# Adds the pictures and videos in smoke/ to the ci-screens branch, in the folder runs/<commit>.
# That branch holds several GB. Only its list of files is fetched, and the new commit is made without a copy of them.
set -eu
run=${SHA::7}
shopt -s nullglob
files=(smoke/*.png smoke/*.mp4)
[ ${#files[@]} -gt 0 ] || exit 0
export GIT_INDEX_FILE; GIT_INDEX_FILE=$(mktemp -u)
export GIT_AUTHOR_NAME="github-actions[bot]" GIT_AUTHOR_EMAIL="41898282+github-actions[bot]@users.noreply.github.com"
export GIT_COMMITTER_NAME=$GIT_AUTHOR_NAME GIT_COMMITTER_EMAIL=$GIT_AUTHOR_EMAIL
# Several jobs publish at once. When another one was faster, start again from its commit.
for try in 1 2 3 4 5 6; do
  if git fetch -q --depth 1 --filter=blob:none origin ci-screens; then
    git read-tree FETCH_HEAD; parent=(-p FETCH_HEAD)
  else
    git read-tree --empty; parent=()
  fi
  for f in "${files[@]}"; do
    git update-index --add --cacheinfo "100644,$(git hash-object -w "$f"),runs/$run/$(basename "$f")"
  done
  commit=$(git commit-tree "$(git write-tree --missing-ok)" "${parent[@]}" -m "Emulator screenshots for $run")
  git push -q origin "$commit:refs/heads/ci-screens" && exit 0
  sleep $((try * 3))
done
exit 1
