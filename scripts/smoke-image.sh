#!/usr/bin/env bash
# Démarre l'image de production avec une base vierge et vérifie qu'elle rend vraiment le service attendu.
#   IMAGE=notclassic-api:test APP_VERSION=local ./scripts/smoke-image.sh
set -euo pipefail
cd "$(dirname "$0")/.."

export IMAGE="${IMAGE:-notclassic-api:test}"
export SMOKE_PORT="${SMOKE_PORT:-18080}"
BASE="http://localhost:${SMOKE_PORT}"
COMPOSE=(docker compose -f compose.smoke.yml)

finish() {
  status=$?
  if [ "$status" -ne 0 ]; then "${COMPOSE[@]}" logs --tail 80 api || true; fi
  "${COMPOSE[@]}" down --volumes --timeout 5 >/dev/null 2>&1 || true
  exit "$status"
}
trap finish EXIT

fail() { echo "✗ $1" >&2; exit 1; }
# Le contenu d'une adresse contient-il ce texte ?
contains() { local text="$1" body; shift; body="$(curl -fsS --max-time 20 "$@")" && [[ "$body" == *"$text"* ]]; }
code() { curl -s -o /dev/null -w '%{http_code}' --max-time 20 "$@"; }
login() { code -X POST "$BASE/api/v1/auth/login" -H 'Content-Type: application/json' -d "{\"email\":\"$1\",\"password\":\"$2\"}"; }

"${COMPOSE[@]}" up -d --quiet-pull
start=$SECONDS
until [ "$(code "$BASE/actuator/health/readiness" || true)" = 200 ]; do
  [ $((SECONDS - start)) -lt "${SMOKE_TIMEOUT:-180}" ] || fail "l'API n'a pas démarré à temps"
  [ -n "$("${COMPOSE[@]}" ps -q --status running api)" ] || fail "le conteneur s'est arrêté"
  sleep 2
done
echo "✓ démarrée en $((SECONDS - start)) s (migrations et données de démo comprises)"

[ -z "${APP_VERSION:-}" ] || contains "\"version\":\"$APP_VERSION\"" "$BASE/actuator/info" || fail "version inattendue"
contains '"collections"' "$BASE/api/v1/home" || fail "accueil"
contains Scarves -H 'Accept-Language: en' "$BASE/api/v1/catalog/categories" || fail "catalogue traduit"
echo "✓ accueil et catalogue"

[ "$(login smoke@example.com smoke-test-password)" = 200 ] || fail "connexion administrateur"
[ "$(login admin@notclassic.local NotClassic-Admin-2026)" = 401 ] || fail "le compte de démonstration doit être refusé"
[ "$(code "$BASE/api/v1/admin/settings")" = 401 ] || fail "back-office ouvert sans connexion"
[ "$(code "$BASE/v3/api-docs")" != 200 ] || fail "documentation OpenAPI exposée"
echo "✓ sécurité : administrateur réel accepté, compte de démo refusé, back-office fermé"

[ "$("${COMPOSE[@]}" exec -T api id -u)" = 10001 ] || fail "le conteneur ne doit pas tourner en root"
docker stats --no-stream --format '✓ mémoire : {{.MemUsage}}' "$("${COMPOSE[@]}" ps -q api)"
