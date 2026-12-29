#!/bin/bash
set -uo pipefail

APP_DIR="/home/qboxserver/mars-alert/_package"
RELAY_DIR="$APP_DIR/mail-relay"
DATA_DIR="/home/qboxserver/mail-relay-data"
RUN_DIR="$APP_DIR/run"

mkdir -p "$RUN_DIR" "$DATA_DIR"
chmod 700 "$DATA_DIR"
trap 'rm -f "$RUN_DIR/mail-relay-install.running"' EXIT
exec > >(tee "$RUN_DIR/mail-relay-install.log") 2>&1

echo "=== Mars Alert mail-relay install start $(date) ==="

if [ ! -d "$RELAY_DIR" ]; then
  echo "ERROR: mail-relay package directory is missing: $RELAY_DIR"
  exit 1
fi

GUNICORN="$(readlink -f /home/qboxserver/bin/gunicorn 2>/dev/null || true)"
QPY=""
if [ -n "$GUNICORN" ] && [ -x "$(dirname "$GUNICORN")/python" ]; then
  QPY="$(dirname "$GUNICORN")/python"
fi
if [ -z "$QPY" ]; then
  echo "ERROR: qdesk Python 3.11 runtime was not found"
  exit 1
fi

echo "Using Python: $("$QPY" -V 2>&1)"

if [ ! -f "$RELAY_DIR/.venv/pyvenv.cfg" ] \
    || ! grep -q 'system-site-packages = true' "$RELAY_DIR/.venv/pyvenv.cfg" 2>/dev/null; then
  rm -rf "$RELAY_DIR/.venv"
  "$QPY" -m venv --system-site-packages "$RELAY_DIR/.venv"
fi

PY="$RELAY_DIR/.venv/bin/python"
if [ ! -x "$PY" ]; then
  echo "ERROR: mail-relay virtualenv was not created"
  exit 1
fi

env -u PIP_NO_INDEX -u PIP_INDEX_URL -u PIP_EXTRA_INDEX_URL PIP_CONFIG_FILE=/dev/null \
  "$PY" -m pip install --index-url https://pypi.org/simple \
  --timeout 120 --retries 10 --prefer-binary --upgrade-strategy only-if-needed \
  -r "$RELAY_DIR/requirements.txt"

# QMatrix replaces the package's mars-alert.conf with the generated service
# config during deployment. Apply the mail-relay Supervisor entries here so
# the generated config and the released package are reconciled at install time.
SUPERVISOR_DIR="/etc/supervisord"
CONFIG="$SUPERVISOR_DIR/mars-alert.conf"
TMP_CONFIG="$RUN_DIR/mars-alert.conf.tmp"
awk '
  BEGIN { inserted = 0 }
  /^environment=MAIL_RELAY_URL=/ { next }
  /^directory=\/home\/qboxserver\/mars-alert\/_package$/ && !inserted {
    print
    print "environment=MAIL_RELAY_URL=\"http://127.0.0.1:18080\""
    inserted = 1
    next
  }
  { print }
' "$CONFIG" > "$TMP_CONFIG"
if ! grep -q '^\[program:mars-alert-mail-relay\]' "$TMP_CONFIG"; then
  cat >> "$TMP_CONFIG" <<EOF

[program:mars-alert-mail-relay]
command=$RELAY_DIR/.venv/bin/python $RELAY_DIR/service.py --host 127.0.0.1 --port 18080 --data-dir $DATA_DIR
directory=$RELAY_DIR
environment=PATH="$RELAY_DIR/.venv/bin:%(ENV_PATH)s"
priority=998
autostart=true
autorestart=true
startsecs=10
startretries=5
user=qboxserver
stdout_logfile=$RUN_DIR/mail-relay.log
stderr_logfile=$RUN_DIR/mail-relay_error.log
stdout_logfile_maxbytes=50MB
stdout_logfile_backups=10
stderr_logfile_maxbytes=50MB
stderr_logfile_backups=10
redirect_stderr=false
EOF
fi
mv "$TMP_CONFIG" "$CONFIG"

supervisorctl reread
supervisorctl update
supervisorctl restart mars-alert
supervisorctl restart mars-alert-mail-relay

echo "=== Mars Alert mail-relay install done $(date) ==="
