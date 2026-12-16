#!/bin/sh
# Creates the example's certificates: a certificate authority (CA), a client certificate
# for the API gateway and a server certificate for the MFA.
#
# Runs in the `certs` container (see docker-compose.yml). Each service gets a volume with only
# its own private key. The CA's private key never leaves this container.
# For the example only: a real deployment gets its certificates from its own CA.
set -eu

GATEWAY=/certs/gateway
MFA=/certs/mfa
DAYS=30

# The CA and both certificates belong together, so keep them as long as they are valid:
# new ones would break the connection between containers that are still running.
if openssl x509 -checkend 86400 -noout -in "$GATEWAY/tls.crt" 2>/dev/null \
  && openssl verify -CAfile "$GATEWAY/ca.crt" "$MFA/tls.crt" >/dev/null 2>&1; then
  echo "The certificates are still valid"
  exit 0
fi

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

openssl req -x509 -newkey rsa:3072 -nodes -days "$DAYS" -subj "/CN=security-example-ca" \
  -addext "basicConstraints=critical,CA:TRUE" -addext "keyUsage=critical,keyCertSign,cRLSign" \
  -keyout "$work/ca.key" -out "$work/ca.crt"

# issue <directory> <common name> <extensions>
issue() {
  openssl req -newkey rsa:3072 -nodes -subj "/CN=$2" -keyout "$1/tls.key" -out "$work/$2.csr"
  printf '%s\n' "$3" > "$work/$2.ext"
  openssl x509 -req -in "$work/$2.csr" -CA "$work/ca.crt" -CAkey "$work/ca.key" -CAcreateserial \
    -days "$DAYS" -extfile "$work/$2.ext" -out "$1/tls.crt"
  cp "$work/ca.crt" "$1/ca.crt"
  # The service runs as a non-root user that this container doesn't know
  chmod 644 "$1/tls.key" "$1/tls.crt" "$1/ca.crt"
}

# The MFA trusts this common name: mfe-adapter.api-gateway.trusted-subjects
issue "$GATEWAY" api-gateway "extendedKeyUsage=clientAuth"
# Also a client certificate, for the container's own health check; the MFA doesn't trust its name as a gateway
issue "$MFA" mfa "extendedKeyUsage=serverAuth,clientAuth
subjectAltName=DNS:mfa,DNS:localhost"

echo "Created new certificates, valid for $DAYS days"
