#!/usr/bin/env bash
# End-to-end smoke test of the security example: browser → MFE → API gateway → MFA.
#
# Usage: ./smoke-test.sh [compose file]
# Tests docker-compose.yml, or the given file, for example docker-compose.prebuilt.yml
# after building the jars it needs.
#
# Starts the example with Docker Compose, checks that
#   1. the MFA is reachable only through the gateway,
#   2. the gateway rejects a request without a known API key,
#   3. a request with the MFE's API key passes the MFA's gateway trust (mTLS) and
#      reaches its session check,
#   4. a client inside the network that sends the gateway's headers itself, without
#      the gateway's client certificate, does not get through,
#   5. the MFE answers, gives the browser its API key at runtime, uncached, and a user who
#      signs in at the identity provider (Keycloak) gets a session and the page they asked for,
#   6. a callback that belongs to no login is refused,
#   7. the signed-in user can add a person, but only with the CSRF token,
#   8. the MFA gets the inner token at the Authorization Service once for the whole session,
#   9. the microservice refuses a request without an inner token, and allows a user only
#      what the roles in the inner token allow,
#  10. a logout with the logout form, which needs the CSRF token too, ends the session at the MFA
#      and, through the browser, at the identity provider (OpenID Connect RP-Initiated Logout 1.0):
#      the browser ends on the MFE's page after the logout, and the next login asks for the password,
#  11. a logout at the identity provider itself ends the session at the MFA, through the identity
#      provider's call to the MFA over mutual TLS (OpenID Connect Back-Channel Logout 1.0),
#  12. the microservice and the Authorization Service answer only over mutual TLS: no client
#      without a certificate from the example's CA gets a connection,
# and stops the example again, with its volumes and network.
#
# The demo users' password and the MFA's client secrets come from SECURITY_MFA_USER_PASSWORD,
# SECURITY_MFA_CLIENT_SECRET and SECURITY_MFA_AUTHZ_CLIENT_SECRET; without them the test makes
# random ones.
set -euo pipefail

cd "$(dirname "$0")"
export COMPOSE_FILE=${1:-docker-compose.yml}

MFE=http://localhost:4200
GATEWAY=http://localhost:8080
API_KEY=security-example-mfe
PATH_UNDER_TEST=/v1/dutch/familyties/lastnames/Smit
IDP=http://localhost:8082
# Only over mutual TLS
AUTHZ=https://localhost:8083
MS=https://localhost:8081
# The addresses inside the network, which the MFA uses
INNER_AUTHZ=https://wiremock-authz:8443
INNER_MS=https://ms:8081
# The demo users, by the role that the Authorization Service gives them
EDITOR=jan
READER=lisa
WITHOUT_ROLES=piet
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

# The status and, for an error, the detail of its problem details
answer_of() {
  answer_of_command curl "$@"
}

# The same, of the request that this command, a curl, makes
answer_of_command() {
  "$@" -s -w '\n%{http_code}' \
    | awk '{ if (match($0, /"detail":"[^"]*"/)) detail = " " substr($0, RSTART + 10, RLENGTH - 11); status = $0 }
           END { print status detail }' || true
}

# curl in the MFA's container, with the MFA's client certificate
as_mfa() {
  docker compose exec -T mfa curl --cacert /certs/ca.crt --cert /certs/tls.crt --key /certs/tls.key "$@"
}

# Signs this user in as a browser with this cookie file does: follows the login to the identity
# provider's sign-in page, and the form back to the MFE. Prints the status and address it ends on.
sign_in() {
  local user=$1 jar=$2 page form
  page=$(curl -sL -c "$jar" -b "$jar" "$MFE/auth/login?redirect_uri=/persons" || true)
  form=$(grep -o 'action="[^"]*"' <<<"$page" | head -1 | cut -d'"' -f2 | sed 's/&amp;/\&/g' || true)
  curl -sL -c "$jar" -b "$jar" -o /dev/null -w '%{http_code} %{url_effective}' \
    --data-urlencode "username=$user" --data-urlencode "password=$SECURITY_MFA_USER_PASSWORD" "${form:-$IDP}" || true
}

# The CSRF token is in a cookie that JavaScript can read; the MFE repeats it in a header
csrf_token_in() {
  awk '$6 == "__Host-XSRF-TOKEN" { print $7 }' "$1"
}

# The masked CSRF token for a form, which GET /auth/csrf gives, new for every request
form_token_in() {
  curl -s -c "$1" -b "$1" "$MFE/auth/csrf" | sed -n 's/.*"token": *"\([^"]*\)".*/\1/p' || true
}

# The hidden fields of the first form on a page, as curl's --data-urlencode arguments
hidden_fields_of() {
  grep -o '<input[^>]*type="hidden"[^>]*>' <<<"$1" | while read -r input; do
    printf -- '--data-urlencode\n%s=%s\n' "$(sed -n 's/.*name="\([^"]*\)".*/\1/p' <<<"$input")" \
      "$(sed -n 's/.*value="\([^"]*\)".*/\1/p' <<<"$input")"
  done
}

# Logs this browser out at the identity provider itself, as its own logout page does: confirms the logout
# with the page's form. Prints the status it ends on.
log_out_at_identity_provider() {
  local jar=$1 page form field fields
  page=$(curl -s -c "$jar" -b "$jar" "$IDP/realms/mfa/protocol/openid-connect/logout" || true)
  form=$(grep -o 'action="[^"]*"' <<<"$page" | head -1 | cut -d'"' -f2 | sed 's/&amp;/\&/g' || true)
  fields=()
  while IFS= read -r field; do fields+=("$field"); done < <(hidden_fields_of "$page")
  # The form's address is relative to the identity provider
  curl -sL -c "$jar" -b "$jar" -o /dev/null -w '%{http_code}' "${fields[@]}" \
    --data-urlencode "confirmLogout=Logout" "$IDP$form" || true
}

# Without the secrets Compose must stop and say which one is missing
for secret in SECURITY_MFA_CLIENT_SECRET SECURITY_MFA_AUTHZ_CLIENT_SECRET SECURITY_MFA_USER_PASSWORD; do
  message=$(SECURITY_MFA_CLIENT_SECRET=x SECURITY_MFA_AUTHZ_CLIENT_SECRET=x SECURITY_MFA_USER_PASSWORD=x env -u "$secret" docker compose config -q 2>&1 || true)
  check "Compose names the missing $secret" yes "$(grep -q "$secret" <<<"$message" && echo yes || echo no)"
done
export SECURITY_MFA_CLIENT_SECRET=${SECURITY_MFA_CLIENT_SECRET:-$(openssl rand -hex 24)}
export SECURITY_MFA_AUTHZ_CLIENT_SECRET=${SECURITY_MFA_AUTHZ_CLIENT_SECRET:-$(openssl rand -hex 24)}
export SECURITY_MFA_USER_PASSWORD=${SECURITY_MFA_USER_PASSWORD:-$(openssl rand -hex 24)}

cookies=$(mktemp)
reader_cookies=$(mktemp)
no_roles_cookies=$(mktemp)
trap 'rm -f "$cookies" "$reader_cookies" "$no_roles_cookies"; docker compose down -v --remove-orphans >/dev/null 2>&1' EXIT

if ! docker compose up -d --build --wait mfe; then
  echo "FAIL  the example starts; the MFE's last log lines:"
  docker compose logs --tail 20 mfe
  exit 1
fi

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

check "the MFE answers" 200 "$(status_of "$MFE/")"
# The API key comes from the runtime configuration, which no browser keeps, and is the one the gateway knows
runtime_cache=$(curl -s -o /dev/null -D - "$MFE/config.json" | tr -d '\r' \
  | awk -F': ' 'tolower($1) == "cache-control" { print $2 }' || true)
runtime_key=$(curl -s "$MFE/config.json" | sed -n 's/.*"apiKey": *"\([^"]*\)".*/\1/p' || true)
check "the MFE gives the browser its API key at runtime, uncached" "no-store $API_KEY" "$runtime_cache $runtime_key"

# The MFA answers 302 through the gateway too, as the API description says (#159)
login=$(curl -s -o /dev/null -w '%{http_code} %{redirect_url}' "$MFE/auth/login?redirect_uri=/persons" || true)
check "the login sends the browser on to the identity provider's sign-in page" \
  "302 $IDP/realms/mfa/protocol/openid-connect/auth" "${login%%\?*}"
check "a login through the MFE leads to the identity provider" "$IDP/realms/mfa" "$(curl -sL -c "$cookies" -b "$cookies" \
  -o /dev/null -w '%{url_effective}' "$MFE/auth/login?redirect_uri=/persons" | cut -d/ -f1-5 || true)"
check "signing in there ends on the page that the login asked for" "200 $MFE/persons" "$(sign_in "$EDITOR" "$cookies")"
# curl marks an HttpOnly cookie with this prefix in its cookie file
check "the login gives the browser a session cookie that JavaScript cannot read" 1 \
  "$(grep -c '^#HttpOnly_.*__Host-mfa-session' "$cookies" || true)"
check "the MFE can ask for the session: there is one" 200 "$(status_of -b "$cookies" "$MFE/auth/session")"
check "the MFE can ask for the session: there is none" 401 "$(status_of "$MFE/auth/session")"

check "a callback that belongs to no login is refused" 401 "$(status_of "$MFE/auth/callback?code=stolen&state=guessed")"
check "a login that asks for a page elsewhere is refused" 400 "$(status_of "$MFE/auth/login?redirect_uri=https://evil.example/")"

csrf_token=$(csrf_token_in "$cookies")
person='{"voornaam":"Smoke","achternaam":"Test"}'
check "adding a person without the CSRF token is refused" "403 A valid CSRF token is required" "$(answer_of \
  -b "$cookies" -H "X-API-Key: $API_KEY" --json "$person" "$MFE/v1/dutch/familyties")"
check "adding a person with the CSRF token works" 201 "$(answer_of \
  -b "$cookies" -H "X-API-Key: $API_KEY" -H "X-XSRF-TOKEN: $csrf_token" --json "$person" "$MFE/v1/dutch/familyties")"

check "the added person can be found" 200 "$(status_of \
  -b "$cookies" -H "X-API-Key: $API_KEY" "$MFE/v1/dutch/familyties/lastnames/Test")"
# WireMock, the simulated Authorization Service, counts the token exchanges (RFC 8693)
check "both requests used the same inner token" 1 "$(as_mfa -s "$INNER_AUTHZ/__admin/requests/count" --json '{
  "method": "POST", "urlPath": "/authz/oauth2/token",
  "formParameters": { "grant_type": { "equalTo": "urn:ietf:params:oauth:grant-type:token-exchange" } } }' \
  | grep -o '"count"[^,}]*' | tr -dc '0-9')"

check "the microservice gets no connection from a client without a certificate" 000 \
  "$(status_of -k "$MS/v1/familyties/lastnames/Test")"
check "the Authorization Service gets no connection from a client without a certificate" 000 \
  "$(status_of -k "$AUTHZ/authz/oauth2/jwks")"
check "with the MFA's certificate the Authorization Service gives the keys of the inner token" 200 \
  "$(as_mfa -s -o /dev/null -w '%{http_code}' "$INNER_AUTHZ/authz/oauth2/jwks" || true)"
check "with the MFA's certificate the microservice refuses a request without an inner token" \
  "401 A valid inner token is required" "$(answer_of_command as_mfa "$INNER_MS/v1/familyties/lastnames/Test")"
check "a user who may only read can sign in" "200 $MFE/persons" "$(sign_in "$READER" "$reader_cookies")"
check "that user can look up a person" 200 "$(status_of \
  -b "$reader_cookies" -H "X-API-Key: $API_KEY" "$MFE/v1/dutch/familyties/lastnames/Test")"
check "that user can't add one" "403 The user's roles don't allow this request" "$(answer_of \
  -b "$reader_cookies" -H "X-API-Key: $API_KEY" -H "X-XSRF-TOKEN: $(csrf_token_in "$reader_cookies")" \
  --json '{"voornaam":"Another","achternaam":"Test"}' "$MFE/v1/dutch/familyties")"
check "a user without roles can sign in" "200 $MFE/persons" "$(sign_in "$WITHOUT_ROLES" "$no_roles_cookies")"
check "that user can't even look up a person" "403 The user's roles don't allow this request" "$(answer_of \
  -b "$no_roles_cookies" -H "X-API-Key: $API_KEY" "$MFE/v1/dutch/familyties/lastnames/Test")"

check "a logout without the CSRF token is refused" "403 A valid CSRF token is required" "$(answer_of \
  -X POST -b "$cookies" "$MFE/auth/logout")"
logout=$(curl -s -c "$cookies" -b "$cookies" -o /dev/null -w '%{http_code} %{redirect_url}' \
  --data-urlencode "_csrf=$(form_token_in "$cookies")" "$MFE/auth/logout" || true)
# The MFA answers 302 through the gateway too, as the API description says (#159)
check "the logout form sends the browser on to the identity provider's logout" \
  "302 $IDP/realms/mfa/protocol/openid-connect/logout" "${logout%%\?*}"
check "the identity provider sends the browser back to the MFE's page after the logout" "200 $MFE/logged-out" \
  "$(curl -sL -c "$cookies" -b "$cookies" -o /dev/null -w '%{http_code} %{url_effective}' "${logout#* }" || true)"
check "after the logout there is no session, even with the old cookie" 401 "$(status_of -b "$cookies" "$MFE/auth/session")"
# curl keeps an expired cookie out of its file
check "the browser no longer has a session at the identity provider" 0 \
  "$(awk '$6 == "KEYCLOAK_IDENTITY" && $7 != ""' "$cookies" | wc -l | tr -d ' ')"
check "the next login asks for the password again" yes "$(curl -sL -c "$cookies" -b "$cookies" \
  "$MFE/auth/login?redirect_uri=/persons" | grep -q 'name="password"' && echo yes || echo no)"

check "a user who logs out at the identity provider has a session at the MFA until then" 200 \
  "$(status_of -b "$reader_cookies" "$MFE/auth/session")"
check "that user can log out at the identity provider" 200 "$(log_out_at_identity_provider "$reader_cookies")"
check "the identity provider's call ended that user's session at the MFA" 401 \
  "$(status_of -b "$reader_cookies" "$MFE/auth/session")"

if (( failures > 0 )); then
  echo "$failures check(s) failed"
  exit 1
fi
echo "All checks passed"
