#!/usr/bin/env bash
# End-to-end smoke test of the security example's trust chain: browser → API gateway → MFA.
#
# Starts the example with Docker Compose, checks that
#   1. the MFA is reachable only through the gateway,
#   2. the gateway rejects a request without a known API key,
#   3. a request with the MFE's API key passes the MFA's gateway trust (mTLS) and
#      reaches its session check,
#   4. a client inside the network that sends the gateway's headers itself, without
#      the gateway's client certificate, does not get through,
# and stops the example again, with its volumes and network.
set -euo pipefail

cd "$(dirname "$0")"

GATEWAY=http://localhost:8080
API_KEY=security-example-mfe
PATH_UNDER_TEST=/v1/dutch/familyties/lastnames/Smit
failures=0

check() {
  local description=$1 expected=$2 actual=$3
  if [[ "$actual" == "$expected" ]]; then
    echo "PASS  $description"
  else
    echo "FAIL  $description: expected $expected, got $actual"
    failures=$((failures + 1))
  fi
}

status_of() {
  curl -s -o /dev/null -w '%{http_code}' "$@" || true
}

trap 'docker compose down -v --remove-orphans >/dev/null 2>&1' EXIT

docker compose up -d --build --wait gateway

check "the MFA publishes no port of its own" 0 "$(docker inspect -f '{{len .HostConfig.PortBindings}}' "$(docker compose ps -q mfa)")"

check "the gateway rejects a request without an API key" 403 "$(status_of "$GATEWAY$PATH_UNDER_TEST")"

check "the gateway rejects the gateway headers sent by the caller itself" 403 "$(status_of \
  -H 'X-API-Key-Validated: true' -H 'X-API-Key-Scope: WRITE' "$GATEWAY$PATH_UNDER_TEST")"

check "with the MFE's API key the request passes gateway trust and needs a session" 401 "$(status_of \
  -H "X-API-Key: $API_KEY" "$GATEWAY$PATH_UNDER_TEST")"

network=$(docker inspect -f '{{range $name, $_ := .NetworkSettings.Networks}}{{$name}}{{end}}' "$(docker compose ps -q mfa)")
inside=$(docker run --rm --network "$network" curlimages/curl -sk -o /dev/null -w '%{http_code}' \
  -H 'X-API-Key-Validated: true' -H 'X-API-Key-Scope: WRITE' "https://mfa:8443$PATH_UNDER_TEST" || true)
check "a client inside the network without the gateway's certificate gets no answer from the MFA" 000 "$inside"

if (( failures > 0 )); then
  echo "$failures check(s) failed"
  exit 1
fi
echo "All checks passed"
