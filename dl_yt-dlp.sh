#!/bin/bash

# --- Configuration ---
REPO="yt-dlp/yt-dlp"
FILE_NAME="yt-dlp_linux"
TARGET_DIR="." # Change this to your preferred installation directory
# ---------------------

echo "🔎 Finding the latest stable release of $REPO..."

# Use GitHub API to get the latest stable release tag
LATEST_TAG=$(curl -fsSL "https://api.github.com/repos/$REPO/releases/latest" | \
  grep '"tag_name":' | \
  head -n 1 | \
  sed -E 's/.*"([^"]+)".*/\1/')

# yt-dlp tags look like 2026.12.12; anything else means the API response was
# not the release we expected (rate limiting, error page, ...).
if ! [[ "$LATEST_TAG" =~ ^[0-9]{4}\.[0-9]{2}\.[0-9]{2}$ ]]; then
    echo "❌ Error: Could not determine the latest release tag (got '$LATEST_TAG')."
    exit 1
fi

echo "✅ Latest stable release is: **$LATEST_TAG**"

DOWNLOAD_URL="https://github.com/$REPO/releases/download/$LATEST_TAG/$FILE_NAME"
TARGET_PATH="$TARGET_DIR/$FILE_NAME"

echo "⬇️ Downloading **$FILE_NAME** from $DOWNLOAD_URL..."

# Download to a temp file first (with --fail, so an HTTP error page is
# never saved over a working binary), then move it into place.
if ! curl -fsSL "$DOWNLOAD_URL" -o "$TARGET_PATH.tmp"; then
    echo "❌ Error: Download failed for $FILE_NAME."
    rm -f "$TARGET_PATH.tmp"
    exit 1
fi

mv "$TARGET_PATH.tmp" "$TARGET_PATH"

echo "👍 Download complete. File saved to: **$TARGET_PATH**"

# Make the downloaded file executable
echo "⚙️ Setting executable permissions..."
chmod +x "$TARGET_PATH"

echo "🎉 **yt-dlp** is now installed and executable!"
echo "You can run it from any location using the command: **$FILE_NAME**"

# Example of how to use it
# echo "Test: $FILE_NAME --version"
# "$TARGET_PATH" --version