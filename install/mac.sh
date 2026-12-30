#!/bin/sh
# Installs Borya, a cat companion for Minecraft, on a Mac with an Apple processor. No sudo, no accounts, no keys.
#
#   sh mac.sh [--player under13|under18|adult] [--brain local|without] [--character curious|playful|quiet|grumpy]
#
# It downloads the program from the releases of this project, compares its checksum, puts it into Applications and lets it
# set itself up. The program downloads the models, compares their checksums too and adds one profile to the launcher.
# Run it again to continue a stopped download or to change the choice.
#
# For tests: BORYA_FROM=folder takes the package from a folder instead of the internet, BORYA_TO=folder replaces Applications.
set -eu

package=Borya-Mac.dmg
releases=https://github.com/WonderMr/mcfriend-advanced/releases/latest/download
minecraft="$HOME/Library/Application Support/minecraft"

fail() { echo "failed: $*"; echo "failed: $*" >&2; exit 1; }

[ "$(uname -s)" = Darwin ] || fail "this script is for a Mac; Windows has install/windows.ps1"
[ "$(sysctl -n hw.optional.arm64 2>/dev/null || echo 0)" = 1 ] || fail "Borya needs a Mac with an Apple processor (M1 or newer)"
version=$(sw_vers -productVersion)
major=${version%%.*}; rest=${version#*.}; minor=${rest%%.*}
[ "$major" -gt 13 ] || { [ "$major" -eq 13 ] && [ "$minor" -ge 3 ]; } || fail "macOS 13.3 or newer is needed, this is $version"
[ -f "$minecraft/launcher_profiles.json" ] || [ -f "$minecraft/launcher_profiles_microsoft_store.json" ] ||
    fail "Minecraft is not found. Install the official launcher, open it once, sign in, close it, then repeat"
# The launcher writes its list of profiles when it closes and would lose the new one.
if pgrep -f -- "Minecraft.app/Contents/|--gameDir .*/Borya/game" >/dev/null; then fail "Minecraft is open. Close the game and the launcher, then repeat"; fi

work=$(mktemp -d)
clean() { hdiutil detach "$work/disk" -quiet 2>/dev/null || true; rm -rf "$work"; }
trap clean EXIT
trap 'exit 1' INT TERM

if [ -n "${BORYA_FROM:-}" ]; then
    cp "$BORYA_FROM/$package" "$BORYA_FROM/SHA256SUMS" "$work/"
else
    echo "downloading $package"
    for file in "$package" SHA256SUMS; do
        curl -fL --retry 3 --silent --show-error -o "$work/$file" "$releases/$file" || fail "$file was not downloaded; check the internet and repeat"
    done
fi
(cd "$work" && grep " $package\$" SHA256SUMS | shasum -a 256 -c - >/dev/null) || fail "the checksum of $package is wrong; do not use this file"
echo "checked: $package"

applications=${BORYA_TO:-/Applications}
[ -w "$applications" ] || { applications="$HOME/Applications"; mkdir -p "$applications"; }
app="$applications/Borya.app"
mkdir "$work/disk"
hdiutil attach "$work/$package" -nobrowse -readonly -noautoopen -mountpoint "$work/disk" -quiet || fail "$package cannot be opened"
codesign --verify --deep --strict "$work/disk/Borya.app" || fail "the program is damaged"
# An older Borya leaves politely and takes the model out of memory.
if pkill -TERM -f "$app/Contents/MacOS/borya" 2>/dev/null; then
    left=15
    while pgrep -f "$app/Contents/MacOS/borya" >/dev/null; do
        [ "$left" -gt 0 ] || fail "Borya is still running. Quit him, then repeat"
        left=$((left - 1)); sleep 1
    done
fi
rm -rf "$app"
ditto "$work/disk/Borya.app" "$app" || fail "the program was not copied to $applications"
echo "installed: $app"

"$app/Contents/MacOS/borya" --install "$@"
