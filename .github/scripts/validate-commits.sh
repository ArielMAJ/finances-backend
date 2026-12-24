#!/usr/bin/env bash
# Checks that the commits between BASE and HEAD follow Conventional Commits. The merge commits don't count.
# Usage: validate-commits.sh BASE HEAD
set -euo pipefail

PATTERN='^(build|chore|ci|docs|feat|fix|perf|refactor|revert|style|test)(\(.+\))?!?: .+'
FAILED=false

while IFS= read -r message; do
  if grep -qiE "$PATTERN" <<<"$message"; then
    echo "Valid: $message"
  else
    echo "::error::Invalid commit message: $message"
    FAILED=true
  fi
done < <(git log --no-merges --format=%s "$1..$2")

if [ "$FAILED" = true ]; then
  cat <<'HELP'

Commit messages must follow Conventional Commits:
  <type>[optional scope][optional !]: <description>

Types: build | chore | ci | docs | feat | fix | perf | refactor | revert | style | test
Breaking changes: use ! after type/scope (e.g. feat!:) or BREAKING CHANGE: in the footer
HELP
  exit 1
fi
