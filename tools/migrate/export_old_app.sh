#!/usr/bin/env bash
# Git Bash wrapper: moves the old test app's settings (org.smarttube.kids, debug build) to Kideo without the PIN.
# See export_old_app.py for the details. Usage: tools/migrate/export_old_app.sh [--no-voice] [--no-push]
set -euo pipefail
cd "$(dirname "$0")/../.."
python tools/migrate/export_old_app.py "$@"
