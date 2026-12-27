#!/bin/sh
set -eu

for tool in firefox mpv python3 gsettings java pactl pipewire pw-cli; do
    command -v "$tool" >/dev/null || { echo "Missing: $tool" >&2; exit 1; }
done

source="$(cd "$(dirname "$0")" && pwd)"
data="${XDG_DATA_HOME:-$HOME/.local/share}"
target="$data/nspotify/app"

"$source/../gradlew" -p "$source" createDistributable

rm -rf "$target"
mkdir -p "$data/nspotify" "$data/applications" "$data/icons/hicolor/scalable/apps"
cp -r "$source/build/compose/binaries/main/app/nspotify" "$target"
cp "$source/build/icon/icon.svg" "$data/icons/hicolor/scalable/apps/nspotify.svg"

cat > "$data/applications/nspotify.desktop" <<ENTRY
[Desktop Entry]
Type=Application
Name=nspotify
Comment=Spotify client
Exec="$target/bin/nspotify" %u
Icon=$data/icons/hicolor/scalable/apps/nspotify.svg
Terminal=false
Categories=AudioVideo;Audio;Player;
MimeType=x-scheme-handler/spotify;
StartupWMClass=me-kotwicha-nspotify-MainKt
ENTRY

if command -v update-desktop-database >/dev/null; then
    update-desktop-database "$data/applications"
fi
