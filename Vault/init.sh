#!/bin/sh
set -eu

: "${VAULT_ADDR:?VAULT_ADDR is required}"
: "${VAULT_TOKEN:?Set VAULT_TOKEN to an operator token before bootstrapping}"
: "${DB_USERNAME:?DB_USERNAME is required}"
: "${DB_PASSWORD:?DB_PASSWORD is required}"
: "${REDIS_PASSWORD:?REDIS_PASSWORD is required}"

vault status >/dev/null
vault login -no-print "$VAULT_TOKEN" >/dev/null

if ! vault secrets list -format=json | grep -q '"secret/"'; then
  vault secrets enable -path=secret kv-v2
fi

if ! vault auth list -format=json | grep -q '"approle/"'; then
  vault auth enable approle
fi

for policy in /vault-data/policies/*.hcl; do
  vault policy write "$(basename "$policy" .hcl)" "$policy"
done

vault kv put secret/application \
  DB_USERNAME="$DB_USERNAME" \
  DB_PASSWORD="$DB_PASSWORD"
vault kv put secret/service-produit REDIS_PASSWORD="$REDIS_PASSWORD"

configure_role() {
  role="$1"
  role_id="$2"
  secret_id="$3"

  [ -n "$role_id" ] || { echo "An AppRole role ID is required for $role" >&2; exit 1; }
  [ -n "$secret_id" ] || { echo "An AppRole secret ID is required for $role" >&2; exit 1; }

  vault write "auth/approle/role/$role" \
    token_policies="$role" \
    token_ttl=1h \
    token_max_ttl=4h \
    secret_id_ttl=0 >/dev/null
  vault write "auth/approle/role/$role/role-id" role_id="$role_id" >/dev/null
  accessors=$(vault list -format=json "auth/approle/role/$role/secret-id")
  for accessor in $(printf '%s' "$accessors" | tr -d '[]",'); do
    vault write -f "auth/approle/role/$role/secret-id-accessor/destroy" \
      secret_id_accessor="$accessor" >/dev/null
  done
  vault write "auth/approle/role/$role/custom-secret-id" secret_id="$secret_id" >/dev/null
}

configure_role service-client "$CLIENT_VAULT_ROLE_ID" "$CLIENT_VAULT_SECRET_ID"
configure_role service-produit "$PRODUIT_VAULT_ROLE_ID" "$PRODUIT_VAULT_SECRET_ID"
configure_role service-commande "$COMMANDE_VAULT_ROLE_ID" "$COMMANDE_VAULT_SECRET_ID"

echo "Vault policies, secrets and AppRoles configured"