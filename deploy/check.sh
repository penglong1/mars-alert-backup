#!/bin/bash
set -u

APP_DIR="/home/qboxserver/mars-alert/_package"
DATA_DIR="/home/qboxserver/mail-relay-data"
FAILED=0

echo "=== Mars Alert mail-relay check ==="
echo "virtualenv: $([ -x "$APP_DIR/mail-relay/.venv/bin/python" ] && echo yes || echo no)"
echo "data directory: $([ -d "$DATA_DIR" ] && echo yes || echo no)"

supervisorctl status mars-alert mars-alert-mail-relay || FAILED=1
curl -fsS --max-time 5 http://127.0.0.1:18080/healthz >/dev/null || FAILED=1
curl -fsS --max-time 5 http://127.0.0.1:18080/api/rules >/dev/null || FAILED=1

exit "$FAILED"
