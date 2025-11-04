#!/bin/bash

# --- Configuration ---
REPO="yt-dlp/yt-dlp"
FILE_NAME="yt-dlp_linux"
TARGET_DIR="." # Change this to your preferred installation directory
# ---------------------

echo "🔎 Finding the latest stable release of $REPO..."

# Use GitHub API to get the latest stable release tag
LATEST_TAG=$(curl -sL "https://api.github.com/repos/$REPO/releases/latest" | \
  grep '"tag_name":' | \
  sed -E 's/.*"([^"]+)".*/\1/')

if [ -z "$LATEST_TAG" ]; then
    echo "❌ Error: Could not determine the latest release tag."
    exit 1
fi

echo "✅ Latest stable release is: **$LATEST_TAG**"

DOWNLOAD_URL="https://github.com/$REPO/releases/download/$LATEST_TAG/$FILE_NAME"
TARGET_PATH="$TARGET_DIR/$FILE_NAME"

echo "⬇️ Downloading **$FILE_NAME** from $DOWNLOAD_URL..."

# Download the file using curl
if ! curl -L "$DOWNLOAD_URL" -o "$TARGET_PATH"; then
    echo "❌ Error: Download failed for $FILE_NAME."
    exit 1
fi

echo "👍 Download complete. File saved to: **$TARGET_PATH**"

# Make the downloaded file executable
echo "⚙️ Setting executable permissions..."
chmod +x "$TARGET_PATH"

echo "🎉 **yt-dlp** is now installed and executable!"
echo "You can run it from any location using the command: **$FILE_NAME**"

# Example of how to use it
# echo "Test: $FILE_NAME --version"
# "$TARGET_PATH" --version