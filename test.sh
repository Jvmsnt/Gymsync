#!/usr/bin/env bash
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"
mkdir -p test-build
javac --release 17 -encoding UTF-8 -Xlint:all -d test-build -cp "lib/*" GymsyncServer.java ApiResponses.java gymsyncapp.java GymsyncCodec.java DesktopLauncher.java GymsyncLocalStore.java GymsyncJdbcSchema.java GymsyncDemoSeeds.java MembershipReport.java GymsyncTest.java
java -ea -Dfile.encoding=UTF-8 -Dgymsync.store.file=memory -cp "test-build:lib/*" GymsyncTest
