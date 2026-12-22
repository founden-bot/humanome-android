#!/bin/sh
# Sends the app's sources and its body to the build repository, whose Linux runners build and test it. The geometry lives
# there and not in the site's repository, which is close to its size limit. No key of any kind goes there.
set -e
cd "$(dirname "$0")/.."
REPO="${TMPDIR:-/tmp}/humanome-android"
URL="$FOUNDEN_BACKEND_URL/enterprise/companies/$FOUNDEN_COMPANY_ID/github/git/founden-bot/humanome-android.git"
mkdir -p "$REPO"
[ -d "$REPO/.git" ] || git -C "$REPO" init -q -b main
rsync -a --delete --exclude .git --exclude build --exclude .gradle --exclude .kotlin --exclude local.properties --exclude .DS_Store --exclude .gitignore --exclude store ./ "$REPO/"
printf 'build/\n.gradle/\n.kotlin/\nlocal.properties\n.DS_Store\n' > "$REPO/.gitignore"
cd "$REPO"
git add -A
git -c user.name="founden-bot" -c user.email="founden-bot@users.noreply.github.com" commit -qm "${1:-Update the app}

Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>" || true
git -c http.postBuffer=157286400 -c http.extraHeader="Authorization: Bearer $FOUNDEN_API_TOKEN" push -qf "$URL" main
git log --oneline | head -1
