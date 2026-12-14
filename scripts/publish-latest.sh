#!/usr/bin/env bash
set -euo pipefail

if [[ "$(git branch --show-current)" != main && "${GITHUB_REF:-}" != refs/heads/main &&
      "${BRANCH_NAME:-}" != main ]]; then
  echo 'This release script requires the main branch.' >&2
  exit 1
fi

commit=$(git rev-parse HEAD)
old=$(git ls-remote origin refs/tags/latest | cut -f1)
if [[ -n "$old" ]]; then
  git push --force-with-lease="refs/tags/latest:$old" origin "$commit:refs/tags/latest"
fi
if gh release view latest >/dev/null 2>&1; then
  gh release edit latest --title 'Latest desktop prerelease' --prerelease --notes "Built from commit $commit."
  gh release upload latest target/release/* --clobber
else
  gh release create latest target/release/* --target "$commit" --prerelease     --title 'Latest desktop prerelease' --notes "Built from commit $commit."
fi
