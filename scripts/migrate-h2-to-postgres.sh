#!/usr/bin/env bash
# Cópia única do H2 do Studio Movimente para o Postgres dedicado.
# Não execute isto contra outro banco da VPS.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
H2_FILE="${H2_FILE:-/var/lib/studio-movimente/rafa}"
JAR="${JAR:-}"

if [[ -z "${SPRING_DATASOURCE_URL:-}" ]]; then
  echo "Defina SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:<porta>/movimente" >&2
  exit 1
fi
if [[ -z "${SPRING_DATASOURCE_USERNAME:-}" || -z "${SPRING_DATASOURCE_PASSWORD:-}" ]]; then
  echo "Defina SPRING_DATASOURCE_USERNAME e SPRING_DATASOURCE_PASSWORD." >&2
  exit 1
fi

if [[ -z "$JAR" ]]; then
  JAR="$(ls -1 "$ROOT"/backend/target/rafa-backend-*.jar 2>/dev/null | head -1 || true)"
fi
if [[ -z "$JAR" || ! -f "$JAR" ]]; then
  echo "Gere o JAR antes: (cd backend && mvn -DskipTests package)" >&2
  exit 1
fi

if systemctl is-active --quiet studio-movimente 2>/dev/null; then
  echo "Pare o serviço antes da cópia: systemctl stop studio-movimente" >&2
  exit 1
fi

echo "H2 de origem: ${H2_FILE}"
echo "Destino: ${SPRING_DATASOURCE_URL}"
echo "O arquivo H2 não será alterado."

exec java -jar "$JAR" --migrate-from-h2 \
  --h2-file "$H2_FILE" \
  --pg-url "$SPRING_DATASOURCE_URL" \
  --pg-user "$SPRING_DATASOURCE_USERNAME" \
  --pg-password "$SPRING_DATASOURCE_PASSWORD" \
  "$@"
