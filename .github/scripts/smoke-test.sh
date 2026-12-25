#!/usr/bin/env bash
# Runs the image with a database, as in production, and uses the application: signs up, logs in and saves a transaction.
# Usage: smoke-test.sh IMAGE
set -euo pipefail

IMAGE=$1
NETWORK=smoke-test
URL=http://localhost:18080

cleanup() {
  docker rm -f smoke-api smoke-db smoke-redis >/dev/null 2>&1 || true
  docker network rm "$NETWORK" >/dev/null 2>&1 || true
}
trap cleanup EXIT
cleanup

docker network create "$NETWORK" >/dev/null
docker run -d --name smoke-db --network "$NETWORK" \
  -e POSTGRES_PASSWORD=smoke -e POSTGRES_DB=finances postgres:16-alpine >/dev/null
docker run -d --name smoke-redis --network "$NETWORK" redis:8-alpine >/dev/null
until docker exec smoke-db pg_isready -q -h 127.0.0.1 -U postgres; do sleep 0.5; done

# The size of the free plan of the host. Any extra argument goes to Java
start() {
  docker rm -f smoke-api >/dev/null 2>&1 || true
  docker run -d --name smoke-api --network "$NETWORK" -p 18080:10000 \
    --memory 512m --cpus 0.5 --read-only --tmpfs /tmp \
    -e PORT=10000 -e REDIS_URL=redis://smoke-redis:6379 -e POSTGRES_HOST=smoke-db -e POSTGRES_PASSWORD=smoke -e POSTGRES_DATABASE=finances \
    -e POSTGRES_CREATE_DROP=update -e CORS_ALLOWED_ORIGINS=http://localhost:4200 \
    -e SECRET_KEY="$(openssl rand -hex 32)" -e JAVA_TOOL_OPTIONS="${1:-}" "$IMAGE" >/dev/null

  for _ in $(seq 240); do
    curl -fs "$URL/health" >/dev/null 2>&1 && return 0
    [ "$(docker inspect -f '{{.State.Running}}' smoke-api)" = true ] || break
    sleep 0.5
  done
  docker logs smoke-api
  echo "::error::The application did not start"
  exit 1
}

boot_time() { docker logs smoke-api 2>&1 | grep -oE 'Started .* in [0-9.]+ seconds' | grep -oE '[0-9.]+ seconds'; }

start "-XX:AOTMode=off"
WITHOUT_CACHE=$(boot_time)
start
WITH_CACHE=$(boot_time)

json() { curl -fsS -H 'Content-Type: application/json' "$@"; }
json "$URL/user/signup" -d '{"name":"Smoke Test","age":30,"email":"smoke@example.com","accountNumber":1,"password":"smoke-password"}' >/dev/null
TOKEN=$(json "$URL/auth/login" -d '{"email":"smoke@example.com","password":"smoke-password"}' | jq -er .token)
AUTH="Authorization: Bearer $TOKEN"
json -H "$AUTH" "$URL/user/me/transactions" -d '{"value":10.5,"description":"Smoke"}' >/dev/null
[ "$(json -H "$AUTH" "$URL/user/me/transactions/total")" = "10.5" ]
[ "$(json -H "$AUTH" "$URL/user/me/transactions" | jq length)" = 1 ]
[ "$(curl -s -o /dev/null -w '%{http_code}' "$URL/user/me")" = 401 ]

USER_NAME=$(docker exec smoke-api whoami)
[ "$USER_NAME" = appuser ]

{
  echo "### Docker image"
  echo "| | |"
  echo "|---|---|"
  echo "| Size | $(docker image inspect -f '{{.Size}}' "$IMAGE" | awk '{printf "%.0f MB", $1/1e6}') |"
  echo "| Start | $WITH_CACHE |"
  echo "| Start without the class cache | $WITHOUT_CACHE |"
  echo "| Memory in use | $(docker stats --no-stream --format '{{.MemUsage}}' smoke-api) |"
} | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
