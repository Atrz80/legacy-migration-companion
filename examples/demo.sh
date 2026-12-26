#!/usr/bin/env bash
# Demo: start the companion watching the synthetic legacy app, then open the panel.
# Fix a javax import in examples/legacy-demo and watch a card appear - no prompting.
set -euo pipefail
cd "$(dirname "$0")/.."
echo "Panel: http://localhost:8090  (Ctrl+C to stop)"
echo "Try it: change 'javax.persistence' to 'jakarta.persistence' in"
echo "  examples/legacy-demo/src/main/java/com/example/legacy/Account.java"
echo "and watch the companion mark it fixed and advise the next step."
exec mvn -q spring-boot:run -Dspring-boot.run.arguments="--companion.project-dir=examples/legacy-demo"
