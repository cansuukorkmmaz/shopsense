#!/usr/bin/env bash
# End-to-end smoke test against a running stack (docker compose up).
# Walks through a customer journey and checks that recommendations come from the engine.
#
#   ./scripts/smoke-test.sh [base-url]        default: http://localhost:8080
#
# Requires curl and jq.
set -euo pipefail

BASE_URL="${1:-http://localhost:8080}"
EMAIL="smoke-$(date +%s)-$RANDOM@example.com"

step() { printf '\n==> %s\n' "$*"; }
fail() { printf 'FAILED: %s\n' "$*" >&2; exit 1; }

api() { # method path [token] [json-body]
  local method=$1 path=$2 token=${3:-} body=${4:-}
  local args=(-sS -f -X "$method" "$BASE_URL$path" -H 'Content-Type: application/json')
  [[ -n $token ]] && args+=(-H "Authorization: Bearer $token")
  [[ -n $body ]] && args+=(-d "$body")
  curl "${args[@]}"
}

step "Waiting for ShopSense to be ready"
for _ in $(seq 1 60); do
  if curl -sf "$BASE_URL/actuator/health/readiness" > /dev/null; then break; fi
  sleep 2
done
curl -sf "$BASE_URL/actuator/health/readiness" > /dev/null || fail "application did not become ready"

step "Register customer $EMAIL"
TOKEN=$(api POST /api/auth/register "" "{\"email\":\"$EMAIL\",\"password\":\"Passw0rd!\",\"fullName\":\"Smoke Test\"}" \
  | jq -r .accessToken)
[[ -n $TOKEN && $TOKEN != null ]] || fail "no access token"

step "Browse the Sci-Fi category"
PRODUCT_ID=$(api GET "/api/products?category=sci-fi&size=1" | jq -r '.content[0].id')
[[ $PRODUCT_ID =~ ^[0-9]+$ ]] || fail "no product found"
echo "product id: $PRODUCT_ID"

step "View, add to cart and order"
api GET "/api/products/$PRODUCT_ID" "$TOKEN" > /dev/null
api POST /api/cart/items "$TOKEN" "{\"productId\":$PRODUCT_ID,\"quantity\":1}" | jq -c '{totalQuantity, totalAmount}'
ORDER_STATUS=$(api POST /api/orders "$TOKEN" | jq -r .status)
[[ $ORDER_STATUS == PLACED ]] || fail "order status was $ORDER_STATUS"
echo "order status: $ORDER_STATUS"

step "Personalised recommendations"
for _ in $(seq 1 20); do
  RECS=$(api GET "/api/recommendations?k=5" "$TOKEN")
  [[ $(jq -r .source <<< "$RECS") == RECOMMENDER ]] && break
  sleep 3 # the engine may still be loading its model
done
jq -c '{source, strategy, items: [.items[] | {sku: .product.sku, name: .product.name, score, reason}]}' <<< "$RECS"
[[ $(jq -r .source <<< "$RECS") == RECOMMENDER ]] || fail "recommendations did not come from the engine"
[[ $(jq '.items | length' <<< "$RECS") -eq 5 ]] || fail "expected 5 recommendations"

step "Similar products"
api GET "/api/products/$PRODUCT_ID/similar?k=3" | jq -c '{source, items: [.items[].product.sku]}'

printf '\nSmoke test passed.\n'
