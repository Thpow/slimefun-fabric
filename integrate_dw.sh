#!/bin/bash
# integrate_dw.sh <branch1> [branch2...] — merge dw branches, build, push if green
cd /home/ubuntu/repos/slimefun-merge || exit 1
git checkout -q main 2>/dev/null; git fetch origin -q
git pull -q origin main 2>/dev/null | tail -1
for b in "$@"; do
  git fetch origin "$b" -q 2>/dev/null
  if git merge --no-edit "origin/$b" > /tmp/merge_$b.log 2>&1; then
    echo "merged $b clean"
  else
    # resolve conflicts by preferring worker versions for pack files, ours for shared
    for f in $(git diff --name-only --diff-filter=U); do
      case "$f" in
        src/main/java/com/slimefun/fabric/SlimefunMod.java|src/main/resources/fabric.mod.json|src/main/resources/slimefun.mixins.json|src/main/java/com/slimefun/fabric/Mechanics.java)
          git checkout --ours "$f";;
        *)
          git checkout --theirs "$f";;
      esac
      git add "$f"
    done
    git commit --no-edit -q && echo "merged $b with conflict resolution"
  fi
done
JAVA_HOME=$HOME/tools/jdk-25.0.5.1+2 PATH=$HOME/tools/jdk-25.0.5.1+2/bin:$PATH ./gradlew build --no-daemon > /tmp/dwbuild.log 2>&1
if grep -q "All 203 required tests passed\|BUILD SUCCESSFUL" /tmp/dwbuild.log && ! grep -q "BUILD FAILED" /tmp/dwbuild.log; then
  git push origin main -q && echo "PUSHED GREEN $(git rev-parse --short HEAD)"
else
  echo "BUILD FAILED — inspect /tmp/dwbuild.log"
  grep -oE "slimefun_game_test_[a-z_0-9]+ failed[^!]*!" /tmp/dwbuild.log | sort -u | head -5
fi
