#!/usr/bin/env bash
# run-discord-bot.sh - build and start the Symja Discord bot.
#
# Token: matheclipse-discord/.env (git-ignored; SYMJA_DISCORD_TOKEN) if it exists,
# otherwise the macOS login Keychain, where it is stored once with
#   security add-generic-password -a "$USER" -s symja-discord-token -w
# (-w last makes security prompt for the value, so it never reaches the shell
# history). It is loaded only inside this script and handed only to the bot, through
# its environment: an argument would show up in the process list. It is never printed.
#
# Usage: tools/run-discord-bot.sh
set -euo pipefail

# Resolve the module root so the script works from any working directory.
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CLASSPATH_FILE="$ROOT/target/bot-classpath.txt"

# Load the token silently: from .env if present, else from the Keychain.
# The item name can be overridden, for example to run a second bot.
TOKEN_ITEM="${SYMJA_DISCORD_TOKEN_ITEM:-symja-discord-token}"
SYMJA_DISCORD_TOKEN=""
if [ -f "$ROOT/.env" ]; then
  # shellcheck disable=SC1091
  . "$ROOT/.env"
elif command -v security > /dev/null 2>&1; then
  SYMJA_DISCORD_TOKEN="$(security find-generic-password -s "$TOKEN_ITEM" -w 2> /dev/null || true)"
fi
if [ -z "$SYMJA_DISCORD_TOKEN" ]; then
  cat >&2 <<MESSAGE
ERROR: no Discord bot token. Either create $ROOT/.env with
SYMJA_DISCORD_TOKEN, or store it in the macOS Keychain:
  security add-generic-password -a "\$USER" -s $TOKEN_ITEM -w
MESSAGE
  exit 1
fi

# Build the bot with the modules it uses. The class path file is written once per
# module; this module is the last one.
(cd "$ROOT/.." && env -u SYMJA_DISCORD_TOKEN mvn -q -pl matheclipse-discord -am -DskipTests \
  test-compile dependency:build-classpath -DincludeScope=runtime \
  -Dmdep.outputFile="$CLASSPATH_FILE")

# Netty loads a native library and Caffeine uses sun.misc.Unsafe. Allow both, so that Java does
# not warn about them; the second option is unknown to Java 21.
JAVA_OPTIONS=(--enable-native-access=ALL-UNNAMED)
if java --sun-misc-unsafe-memory-access=allow -version > /dev/null 2>&1; then
  JAVA_OPTIONS+=(--sun-misc-unsafe-memory-access=allow)
fi

SYMJA_DISCORD_TOKEN="$SYMJA_DISCORD_TOKEN" exec java "${JAVA_OPTIONS[@]}" \
  -cp "$ROOT/target/classes:$(cat "$CLASSPATH_FILE")" org.matheclipse.discord.SymjaBot
