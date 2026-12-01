# DiscordBotJava

A feature-rich Discord music bot built with Java 21, JDA (Java Discord API), and DAVE for high-quality audio playback. Supports YouTube, Spotify, SoundCloud, and direct audio links with advanced queue management, audio filters, and an embedded HTTP API.

---

## ✨ Features

### 🎵 Music Playback
- **Multi-source support**: YouTube (via yt-dlp), Spotify (tracks/playlists/albums), SoundCloud, direct audio URLs
- **High-quality audio**: DAVE (Discord Audio Voice Encryption) with native libdave.so for Opus encryption
- **FFmpeg-powered**: Transcodes/processes audio streams on-the-fly

### 📋 Queue Management
- Per-guild isolated queues with persistence
- Play, pause, resume, skip, seek, shuffle, loop
- Queue viewing, clearing, reordering (swap, goto, remove)
- Cached queue support (save/load queue snapshots)

### 🔊 Audio Effects
- Real-time filters: bassboost, nightcore, vaporwave, 8D, karaoke, tremolo, vibrato, and more
- Volume control (0–200%)

### 🛠️ Admin & Utility
- Bot statistics, server list, queue debugging
- Embedded HTTP API (port 8086) for external control
- Redis caching for YouTube/Spotify metadata
- Automatic yt-dlp updates via helper script

### 💬 Prefix Commands
Default prefix: `&` (configurable via `BOT_PREFIX` environment variable)

| Command | Aliases | Description |
|---------|---------|-------------|
| **Music** | | |
| `play <query>` | `p` | Play a song or resume/pause current |
| `skip` | `s` | Skip current track |
| `queue` | `q` | Show the current queue |
| `nowplaying` | `np` | Show currently playing track |
| `pause` | | Pause playback |
| `resume` | `r` | Resume playback |
| `stop` / `disconnect` | `dc`, `leave` | Stop and leave voice channel |
| `volume <0-200>` | `vol` | Set volume |
| `seek <time>` | | Seek to position (mm:ss or hh:mm:ss) |
| `shuffle` | | Shuffle the queue |
| `loop` | | Toggle loop mode (off/track/queue) |
| `remove <index>` | `rm` | Remove track by queue position |
| `swap <i> <j>` | | Swap two tracks in queue |
| `goto <index>` | | Jump to a specific track |
| `clearqueue` | `cq` | Clear the entire queue |
| `filter <name>` | `f` | Apply audio filter (see `filter list`) |
| `lyrics [query]` | | Fetch lyrics for current or searched track |
| `search <query>` | `sc` | Search YouTube and pick a result |
| `cachequeue` | `cache` | Save current queue to cache |
| **Utility** | | |
| `help` | `h` | List all commands |
| `ping` | | Check bot latency |
| `uptime` | | Show bot uptime |
| `report <text>` | | Send feedback to bot owner |
| `reload` | | Reload configuration (admin) |
| `restart` | | Restart the bot (admin) |
| `checkffmpeg` | | Verify FFmpeg installation |
| `version` | `v` | Show bot version |
| **Admin** | | |
| `servers` | | List connected guilds |
| `stats` | | Bot memory/CPU stats |
| `queues` | | Debug all guild queues |
| `youtuberequest <url>` | | Test yt-dlp extraction |

---

## 📋 Requirements

| Requirement | Version / Notes |
|-------------|-----------------|
| **Java** | 21 (JDK) |
| **Maven** | 3.8+ (for building) |
| **FFmpeg** | `ffmpeg` & `ffprobe` on `PATH` (or configure via `FFMPEG_PATH`/`FFPROBE_PATH` env vars) |
| **yt-dlp** | Executable `./yt-dlp_linux` in project root (auto-fetched via `./dl_yt-dlp.sh`) |
| **libdave.so** | Bundled in `discordbot/src/main/resources/natives/linux-x86-64/` (Linux x86-64 only) |
| **Redis** | Optional, for metadata caching (configured via environment variables) |

---

## ⚙️ Configuration

The bot is configured entirely via **environment variables**. Create a `.env` file in the project root (copy from `.env.example`):

```bash
cp .env.example .env
# Edit .env with your values
```

### All Variables Required (No Defaults)
| Category | Variable | Description |
|----------|----------|-------------|
| **Discord** | `DISCORD_TOKEN` | Your Discord bot token (from Developer Portal) |
| **Bot** | `BOT_PREFIX` | Command prefix (e.g., `&`) |
|  | `LEAVE_ON_END_QUEUE` | Seconds before leaving voice channel when queue ends |
|  | `CACHE_DURATION` | Redis cache TTL (seconds) |
|  | `BOT_OWNER_ID` | Bot owner/user ID (for admin commands) |
|  | `FFMPEG_PATH` | FFmpeg executable path (e.g., `ffmpeg` or `/usr/bin/ffmpeg`) |
|  | `FFPROBE_PATH` | FFprobe executable path |
| **Redis** | `REDIS_HOST` | Redis server host |
|  | `REDIS_PORT` | Redis server port |
|  | `REDIS_PASSWORD` | Redis password |
|  | `REDIS_TIMEOUT_MS` | Connection timeout (ms) |
|  | `REDIS_MAX_TOTAL` | Max total connections in pool |
|  | `REDIS_MAX_IDLE` | Max idle connections in pool |
| **Spotify** | `SPOTIFY_CLIENT_ID` | Spotify app client ID |
|  | `SPOTIFY_CLIENT_SECRET` | Spotify app client secret |
|  | `SPOTIFY_CONNECT_TIMEOUT_MS` | API connect timeout (ms) |
|  | `SPOTIFY_SOCKET_TIMEOUT_MS` | API socket timeout (ms) |

> ⚠️ **Security**: Never commit `.env` to version control. It's in `.gitignore`. The `.env.example` contains **no defaults** — you must fill in every value. **Rotate any credentials** that were previously in config files.

---

## 🏗️ Building

From the **repository root**:

```bash
# Make scripts executable (first time only)
chmod +x build.sh dl_yt-dlp.sh

# Download yt-dlp (required for YouTube playback)
./dl_yt-dlp.sh

# Build the shaded JAR
./build.sh
```

This produces `discordbot.jar` in the repo root (copied from `discordbot/target/discordbot.jar`).

### Manual Maven build (from `discordbot/` directory)
```bash
cd discordbot
mvn clean package
# Output: target/discordbot.jar
```

---

## ▶️ Running

**Always run from the repository root** (not `discordbot/`), because the bot resolves `.env`, `yt-dlp_linux`, and `logs/` relative to the process CWD.

```bash
# Standard launch (Linux x86-64 with DAVE native library)
java --enable-native-access=ALL-UNNAMED \
     -Djava.library.path=/opt/libdave \
     -jar discordbot.jar
```

- `-Djava.library.path=/opt/libdave` — Point to a directory containing `libdave.so` (the Maven build copies it to `discordbot/target/natives/`, but the default launch config expects `/opt/libdave`). You can also copy `libdave.so` there manually.
- `--enable-native-access=ALL-UNNAMED` — Required for JDA's DAVE integration (JDK 16+).
- The bot loads configuration from `.env` in the working directory (or from exported environment variables).

### Logging
Logs go to `logs/` (auto-created). Log4j2 configuration in `discordbot/src/main/resources/log4j2.xml`.

---

## 🏛️ Architecture Overview

```
discordbot/
├── src/main/java/com/
│   ├── buffolollo/Bot.java           # Entry point, JDA init, shutdown hooks
│   ├── Commands/                     # Prefix commands (auto-discovered via Reflections)
│   │   ├── music/                    # Playback & queue commands
│   │   ├── admin/                    # Owner/admin diagnostics
│   │   └── utils/                    # Help, ping, uptime, etc.
│   ├── Events/                       # JDA event listeners (CommandListener, Ready, QueueEvents)
│   ├── AudioClasses/                 # Per-guild queue state (Queue, Queues, Song, SongData, Filter)
│   ├── audio/                        # Low-level audio pipeline
│   │   ├── AudioExecutors.java       # Thread pools (IO, FFmpeg, timers)
│   │   ├── FfmpegStream.java         # FFmpeg process management
│   │   ├── ProcessRunner.java        # Hard-timeout process execution
│   │   ├── PlaybackSession.java      # Per-guild playback lifecycle
│   │   ├── PcmBuffer.java            # PCM frame buffer
│   │   ├── Notifier.java             # Completion callbacks
│   │   └── SessionListener.java      # DAVE session events
│   ├── functions/                    # High-level playback helpers (Search, PlayStream, QueueHandler, Resmessage)
│   ├── utils/                        # Config (env-based), Redis, Spotify, YouTube, command registry, utilities
│   └── Api/                          # Embedded HTTP API (BotApi.java on port 8086)
├── src/main/resources/
│   ├── log4j2.xml                    # Logging config
│   └── natives/linux-x86-64/libdave.so  # DAVE native library
├── pom.xml                           # Maven build (shade plugin, dependencies)
├── build.sh                          # Build + copy JAR to root
└── dl_yt-dlp.sh                      # Fetch latest yt-dlp binary
```

### Key Design Points
- **Command auto-discovery**: Implement `com.utils.Command`, place in `com.Commands.*` — `CommandHandler` scans via Reflections.
- **Thread pools**: All blocking I/O (yt-dlp, FFmpeg, Redis, HTTP) runs on `AudioExecutors` pools, never on JDA event threads.
- **Per-guild state**: `Queues.getOrCreate(guildId, factory)` — never use static maps.
- **PlaybackSession**: Async playlist/queue work checks `PlaybackSession` so `/disconnect` can cancel it cleanly.
- **ProcessRunner**: Wraps `yt-dlp` and `ffmpeg` with hard timeouts and process reaping.
- **Configuration**: Environment-variable-based via `com.utils.Config` — no YAML files, no secrets in code.

---

## 🔧 Development

### Adding a Command
1. Create a class in `com.Commands.<category>` implementing `com.utils.Command`.
2. Implement `getName()`, `getDescription()`, `getAliases()`, `needQueue()`, `needVoice()`, `execute()`.
3. Rebuild — no manual registration needed.

### Dependencies
Managed in `discordbot/pom.xml`. Notable:
- **JDA 6.7.0** (Discord API)
- **jdave-api 0.1.5** (DAVE audio encryption)
- **java-youtube-downloader** (yt-dlp wrapper)
- **spotify-web-api-java** (Spotify metadata)
- **jedis 5.0.0** (Redis client)
- **GeniusLyricsAPI** (lyrics fetching)
- **java_express_api**, **youtube_searcher** (custom internal libs from JitPack)

---

## 🐛 Troubleshooting

| Issue | Fix |
|-------|-----|
| `UnsatisfiedLinkError: libdave.so` | Ensure `-Djava.library.path` points to a dir containing `libdave.so` (copy from `discordbot/target/natives/` or `discordbot/src/main/resources/natives/linux-x86-64/`) |
| `ffmpeg not found` | Install FFmpeg (`apt install ffmpeg`) or set `FFMPEG_PATH`/`FFPROBE_PATH` in `.env` |
| `yt-dlp: command not found` | Run `./dl_yt-dlp.sh` from repo root; ensures `./yt-dlp_linux` exists and is executable |
| `Token invalid` | Set `DISCORD_TOKEN` in `.env` with your bot token from Discord Developer Portal |
| `No audio / robot voice` | DAVE native lib missing or wrong architecture (Linux x86-64 only) |
| Shade plugin duplicate-class warnings | Expected; harmless. |
| `DISCORD_TOKEN environment variable is required` | Create `.env` from `.env.example` and set `DISCORD_TOKEN` |

---

## 📄 License

This project is private / unlicensed. All rights reserved by the author.

---

## 👤 Author

**Buffolollo** — Discord bot developer.  
Built with ☕ Java 21, 🎵 JDA, and ❤️.