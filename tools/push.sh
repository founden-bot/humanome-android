#!/bin/sh
# Sends the app's sources and its body to the build repository, whose Linux runners build and test it. The geometry lives
# there and not in the site's repository, which is close to its size limit. No key of any kind goes there.
set -e
cd "$(dirname "$0")/.."
REPO="${TMPDIR:-/tmp}/humanome-android"
URL="$FOUNDEN_BACKEND_URL/enterprise/companies/$FOUNDEN_COMPANY_ID/github/git/founden-bot/humanome-android.git"
# The repository is made when it is missing (24 Dec 2026: the first one became founden-bot/humanome-pose, private, and this app starts anew in a public one).
# All companies together may make one public repository in 15 minutes: the answer then says when the next may go.
door() { curl -s -m 60 -X POST "$FOUNDEN_BACKEND_URL/enterprise/companies/$FOUNDEN_COMPANY_ID/github" -H "Authorization: Bearer $FOUNDEN_API_TOKEN" -H "Content-Type: application/json" -d "$1"; }
standing() { door '{"method":"GET","path":"/repos/founden-bot/humanome-android"}' | grep -q '"full_name": *"founden-bot/humanome-android"'; }
if ! standing; then
  SAID=$(door '{"method":"POST","path":"/user/repos","body":{"name":"humanome-android","description":"Humanome for Android: build repository","has_issues":false,"has_wiki":false,"has_projects":false}}')
  standing || { echo "founden-bot/humanome-android does not stand yet, nothing was sent: $SAID" >&2; exit 1; }
fi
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
