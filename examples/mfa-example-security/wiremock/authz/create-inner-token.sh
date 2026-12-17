#!/bin/sh
# Prepares the simulated Authorization Service: a key pair, an inner token signed with it, and
# WireMock's mappings with both filled in.
#
# Runs in the `authz-token` container (see docker-compose.yml) before WireMock starts. The private
# key never leaves this container.
# For the example only: a real Authorization Service makes a token for each user, with that user's
# roles, that lives for minutes. Here every user gets the same token, which outlives the example.
set -eu

MAPPINGS=/authz/mappings
DAYS=30

# The secret goes into a JSON file, and HTTP Basic authentication encodes other characters
case "$SECURITY_MFA_AUTHZ_CLIENT_SECRET" in
  *[!A-Za-z0-9._-]*)
    echo "SECURITY_MFA_AUTHZ_CLIENT_SECRET can have only letters, digits, dots, dashes and underscores" >&2
    exit 1 ;;
esac

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

base64url() {
  openssl base64 -A | tr '+/' '-_' | tr -d '='
}

openssl genrsa -out "$work/key.pem" 2048 2>/dev/null
modulus=$(openssl rsa -in "$work/key.pem" -noout -modulus | cut -d= -f2 | xxd -r -p | base64url)
# New for every key, so the MFA asks for the new key when it sees the new token
key_id=$(openssl rand -hex 8)

now=$(date +%s)
header=$(printf '{"alg":"RS256","typ":"at+jwt","kid":"%s"}' "$key_id" | base64url)
claims=$(printf '{"iss":"http://wiremock-authz:8080/authz","aud":"family-ties","client_id":"security-mfa","sub":"jan","roles":["USER","READ_WRITE"],"scope":"READ_WRITE","jti":"%s","iat":%s,"exp":%s}' \
  "$(openssl rand -hex 16)" "$now" $((now + DAYS * 86400)) | base64url)
signature=$(printf '%s' "$header.$claims" | openssl dgst -sha256 -sign "$work/key.pem" | base64url)

mkdir -p "$MAPPINGS"
sed -e "s/@CLIENT_SECRET@/$SECURITY_MFA_AUTHZ_CLIENT_SECRET/" \
  -e "s/@INNER_TOKEN@/$header.$claims.$signature/" \
  -e "s/@KEY_ID@/$key_id/" -e "s/@MODULUS@/$modulus/" \
  /token-exchange.json > "$MAPPINGS/token-exchange.json"

echo "Created an inner token, valid for $DAYS days"
