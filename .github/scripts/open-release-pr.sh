#!/usr/bin/env bash
# Opens the pull request from dev to main, with the version that its commits ask for:
# a breaking change is a new major, a feat is a new minor, and anything else is a new patch.
set -euo pipefail

RANGE="origin/main..HEAD"
if [ -z "$(git log --no-merges --format=%h $RANGE)" ]; then
  echo "Nothing to release."
  exit 0
fi

# The last version is the highest one among the tags and the releases that main already has
LATEST=$( {
  git tag --merged origin/main
  git log origin/main --merges --format=%s | sed -nE 's#.*/release/([0-9]+\.[0-9]+\.[0-9]+)$#\1#p'
} | sed 's/^v//' | grep -E '^[0-9]+\.[0-9]+\.[0-9]+$' | sort -V | tail -1)
IFS=. read -r MAJOR MINOR PATCH <<<"${LATEST:-0.0.0}"

if grep -qE '^([a-z]+(\(.+\))?!:|BREAKING[ -]CHANGE:)' <<<"$(git log --no-merges --format='%s%n%b' $RANGE)"; then
  VERSION="$((MAJOR + 1)).0.0"
elif grep -qiE '^feat(\(.+\))?:' <<<"$(git log --no-merges --format=%s $RANGE)"; then
  VERSION="$MAJOR.$((MINOR + 1)).0"
else
  VERSION="$MAJOR.$MINOR.$((PATCH + 1))"
fi
BRANCH="release/$VERSION"
echo "Last version: ${LATEST:-none}. Next version: $VERSION"

git push --force-with-lease origin "HEAD:refs/heads/$BRANCH"

BODY=$(printf "Release \`%s\`.\n\n%s\n" "$VERSION" "$(git log --no-merges --reverse --format='- %s (%h)' $RANGE)")
OPEN=$(gh pr list --base main --head "$BRANCH" --state open --json number --jq '.[0].number // empty')
if [ -n "$OPEN" ]; then
  gh pr edit "$OPEN" --body "$BODY"
elif ! gh pr create --base main --head "$BRANCH" --title "release: $VERSION" --body "$BODY"; then
  # This needs a setting of the repository: Actions > General > Allow GitHub Actions to create pull requests
  echo "::warning::Open the PR by hand: $GITHUB_SERVER_URL/$GITHUB_REPOSITORY/compare/main...$BRANCH?expand=1"
fi
