#!/bin/sh
# Creates the example's certificates: a certificate authority (CA), client certificates for the
# API gateway and for Keycloak, and certificates for the MFA, the microservice and the Authorization
# Service, which each serve TLS and are the client certificate for their own calls over mutual TLS.
#
# Runs in the `certs` container (see docker-compose.yml). Each service gets a volume with only
# its own private key. The CA's private key never leaves this container.
# For the example only: a real deployment gets its certificates from its own CA.
set -eu

GATEWAY=/certs/gateway
MFA=/certs/mfa
MS=/certs/ms
AUTHZ=/certs/authz
KEYCLOAK=/certs/keycloak
DAYS=30

# The CA and the certificates belong together, so keep them as long as they are valid:
# new ones would break the connections between containers that are still running.
if openssl x509 -checkend 86400 -noout -in "$GATEWAY/tls.crt" 2>/dev/null \
  && openssl verify -CAfile "$GATEWAY/ca.crt" "$MFA/tls.crt" "$MS/tls.crt" "$AUTHZ/tls.crt" "$KEYCLOAK/tls.crt" >/dev/null 2>&1 \
  && [ -s "$AUTHZ/keystore.p12" ] && [ -s "$KEYCLOAK/keystore.p12" ]; then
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
# Each of these is a client certificate too: the MFA's for the microservice and the Authorization
# Service, the microservice's for the Authorization Service's keys, and every one for the
# container's own health check. The MFA doesn't trust their names as a gateway.
issue "$MFA" mfa "extendedKeyUsage=serverAuth,clientAuth
subjectAltName=DNS:mfa,DNS:localhost"
issue "$MS" ms "extendedKeyUsage=serverAuth,clientAuth
subjectAltName=DNS:ms,DNS:localhost"
issue "$AUTHZ" wiremock-authz "extendedKeyUsage=serverAuth,clientAuth
subjectAltName=DNS:wiremock-authz,DNS:localhost"
# Keycloak's client certificate, for its back-channel logouts straight to the MFA. The MFA doesn't trust
# its name as a gateway.
issue "$KEYCLOAK" keycloak "extendedKeyUsage=clientAuth"

# WireMock reads only Java key stores, so the Authorization Service also gets its key and the CA
# in PKCS#12, with a password that is new every time and is next to them in its volume:
# it protects nothing that the volume doesn't, and is never written anywhere else.
openssl rand -hex 24 > "$AUTHZ/store-password"
openssl pkcs12 -export -name wiremock-authz -inkey "$AUTHZ/tls.key" -in "$AUTHZ/tls.crt" \
  -passout "file:$AUTHZ/store-password" -out "$AUTHZ/keystore.p12"
# -jdktrust marks the CA as trusted for Java
openssl pkcs12 -export -nokeys -in "$work/ca.crt" -jdktrust anyExtendedKeyUsage \
  -passout "file:$AUTHZ/store-password" -out "$AUTHZ/truststore.p12"
chmod 644 "$AUTHZ/store-password" "$AUTHZ/keystore.p12" "$AUTHZ/truststore.p12"

# Keycloak presents its client certificate from a PKCS#12 key store too, with a password of its own
openssl rand -hex 24 > "$KEYCLOAK/store-password"
openssl pkcs12 -export -name keycloak -inkey "$KEYCLOAK/tls.key" -in "$KEYCLOAK/tls.crt" \
  -passout "file:$KEYCLOAK/store-password" -out "$KEYCLOAK/keystore.p12"
chmod 644 "$KEYCLOAK/store-password" "$KEYCLOAK/keystore.p12"

echo "Created new certificates, valid for $DAYS days"
