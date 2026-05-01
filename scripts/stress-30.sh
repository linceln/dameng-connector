#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ROUNDS="${1:-30}"

DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-5236}"
DB_USER="${DB_USER:-SYSDBA}"
DB_PASSWORD="${DB_PASSWORD:-SYSDBA001}"
DB_NAME="${DB_NAME:-DM8_TEST}"
TABLE_NAME="${TABLE_NAME:-SYSDBA.CDC_POC_20260501}"
SERVER_NAME="${SERVER_NAME:-dameng-stress-local}"

OFFSET_FILE="${OFFSET_FILE:-/tmp/dameng-offset.txt}"
HISTORY_FILE="${HISTORY_FILE:-/tmp/dameng-history.txt}"
PROPS_FILE="${PROPS_FILE:-/tmp/dameng-stress.properties}"
RUN_LOG="${RUN_LOG:-/tmp/dameng-stress-runner.log}"

rm -f "$OFFSET_FILE" "$HISTORY_FILE" "$PROPS_FILE" "$RUN_LOG"

cd "$ROOT"
mvn -pl debezium-connector -DskipTests -Dcheckstyle.skip=true -Dspotbugs.skip=true \
  test-compile dependency:build-classpath -Dmdep.outputFile=/tmp/dameng-cp.txt -DincludeScope=test >/tmp/dameng-stress-build.log 2>&1

CP="$ROOT/debezium-connector/target/test-classes:$ROOT/debezium-connector/target/classes:$(cat /tmp/dameng-cp.txt)"

cat > "$PROPS_FILE" <<EOF
name=dameng-engine-stress
offset.storage.file.filename=$OFFSET_FILE
offset.flush.interval.ms=60000
database.hostname=$DB_HOST
database.port=$DB_PORT
database.user=$DB_USER
database.password=$DB_PASSWORD
database.server.id=85701
table.include.list=$TABLE_NAME
database.history.file.filename=$HISTORY_FILE
database.server.name=$SERVER_NAME
database.dbname=$DB_NAME
key.converter.schemas.enable=false
value.converter.schemas.enable=false
database.serverTimezone=UTC
database.connection.adapter=logminer
log.mining.strategy=online_catalog
log.mining.continuous.mine=false
log.mining.view.fetch.size=1000
poll.interval.ms=1000
snapshot.mode=schema_only
debezium.source.transaction.auto.commit.timeout.ms=2000
EOF

java -cp "$CP" org.devlive.connector.DamengEmbeddedRunner --props="$PROPS_FILE" --run-ms=90000 >"$RUN_LOG" 2>&1 &
echo $! >/tmp/dameng-runner.pid
sleep 8
java -cp "$CP" org.devlive.connector.DamengDmlPump \
  --url="jdbc:dm://$DB_HOST:$DB_PORT/$DB_NAME" \
  --user="$DB_USER" \
  --password="$DB_PASSWORD" \
  --table="$TABLE_NAME" \
  --rounds="$ROUNDS"

wait "$(cat /tmp/dameng-runner.pid)" || true

expected=$((ROUNDS * 3))
captured="$(grep 'SUMMARY dml_events=' "$RUN_LOG" | tail -n1 | awk -F= '{print $2}' | tr -d '[:space:]')"
success="$(grep 'SUMMARY success=' "$RUN_LOG" | tail -n1 | awk -F= '{print $2}' | tr -d '[:space:]')"

if [[ -z "$captured" ]]; then
  captured=0
fi

loss_rate="$(awk -v got="$captured" -v expected="$expected" 'BEGIN { got=got+0; expected=expected+0; printf "%.2f%%", ((expected-got)/expected)*100 }')"

echo "rounds=$ROUNDS"
echo "expected_dml=$expected"
echo "captured_dml=$captured"
echo "dml_loss_rate=$loss_rate"
echo "runner_success=$success"
echo "run_log=$RUN_LOG"
