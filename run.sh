#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

if ! command -v javac >/dev/null 2>&1 || ! command -v java >/dev/null 2>&1; then
    echo "Error: Java (JDK 17+) is required but was not found on PATH." >&2
    exit 1
fi

mkdir -p build
javac -encoding UTF-8 -d build -cp "lib/*" GymsyncServer.java ApiResponses.java gymsyncapp.java GymsyncCodec.java DesktopLauncher.java GymsyncLocalStore.java GymsyncJdbcSchema.java GymsyncDemoSeeds.java MembershipReport.java
exec java -Dfile.encoding=UTF-8 -cp "build:lib/*" GymsyncServer "$@"
