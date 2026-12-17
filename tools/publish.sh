#!/bin/bash
# Copy the newest APK from a private app repo's release into the downloads repo,
# then update latest.json so the apps see the update.
# usage: publish.sh <code repo> <apk name> <package> <base versionCode> "<notes>"
set -euo pipefail
REPO=$1; APK=$2; PKG=$3; BASE=$4; NOTES=$5
OWNER=ndsarode17-ctrl; DL=ndsarode-apps; WORK=$(mktemp -d)
TAG=$(gh api repos/$OWNER/$REPO/releases/latest --jq .tag_name)
RUN=${TAG#build-}; VC=$((BASE + RUN))
AID=$(gh api repos/$OWNER/$REPO/releases/latest --jq ".assets[] | select(.name==\"$APK\") | .id")
gh api -H "Accept: application/octet-stream" repos/$OWNER/$REPO/releases/assets/$AID > $WORK/$APK
cd /home/claude/$DL && git pull -q
mkdir -p apks && cp $WORK/$APK apks/$APK
URL="https://github.com/$OWNER/$DL/raw/main/apks/$APK"
python3 - "$PKG" "$VC" "$URL" "$NOTES" "${APK%.apk}" <<'PY'
import json, sys
pkg, vc, url, notes, name = sys.argv[1:]
d = json.load(open('latest.json'))
d.setdefault('apps', {})[pkg] = {'name': name, 'versionCode': int(vc), 'apk': url, 'notes': notes}
json.dump(d, open('latest.json', 'w'), indent=2)
PY
git add latest.json apks/$APK && git -c user.name="Claude" -c user.email="noreply@anthropic.com" commit -qm "$APK build $VC" && git -c push.negotiate=true push -q 2>&1 | grep -v negotiat || true
echo "published $PKG versionCode $VC"
