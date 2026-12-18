#!/bin/sh
# Prepares the simulated Authorization Service: a key pair, an inner token for each demo user
# signed with it, and WireMock's mappings with these filled in.
#
# Runs in the `authz-token` container (see docker-compose.yml) before WireMock starts. The private
# key never leaves this container.
# For the example only: a real Authorization Service makes a token when it is asked for one, that
# lives for minutes. Here the tokens are made beforehand, and outlive the example.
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

# The inner token (RFC 9068) for this user, with these roles as a JSON array
inner_token() {
  claims=$(printf '{"iss":"https://wiremock-authz:8443/authz","aud":"family-ties","client_id":"security-mfa","sub":"%s","roles":%s,"jti":"%s","iat":%s,"exp":%s}' \
    "$1" "$2" "$(openssl rand -hex 16)" "$now" $((now + DAYS * 86400)) | base64url)
  signature=$(printf '%s' "$header.$claims" | openssl dgst -sha256 -sign "$work/key.pem" | base64url)
  printf '%s' "$header.$claims.$signature"
}

mkdir -p "$MAPPINGS"
sed -e "s/@CLIENT_SECRET@/$SECURITY_MFA_AUTHZ_CLIENT_SECRET/" \
  -e "s/@INNER_TOKEN_JAN@/$(inner_token jan '["EDITOR"]')/" \
  -e "s/@INNER_TOKEN_LISA@/$(inner_token lisa '["READER"]')/" \
  -e "s/@INNER_TOKEN_PIET@/$(inner_token piet '[]')/" \
  -e "s/@KEY_ID@/$key_id/" -e "s/@MODULUS@/$modulus/" \
  /token-exchange.json > "$MAPPINGS/token-exchange.json"

echo "Created the inner tokens, valid for $DAYS days"
