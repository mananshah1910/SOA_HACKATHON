#!/usr/bin/env bash
set -euo pipefail

GATEWAY="http://localhost:8080"

echo "========================================================================"
echo "  CRAVEDASH (PS034) - REVIEW 2 LIVE VERIFICATION DEMO"
echo "========================================================================"

echo ""
echo "------------------------------------------------------------------------"
echo "  RUBRIC 1: MICROSERVICE SERVICE IMPLEMENTATION & SERVICE DISCOVERY"
echo "------------------------------------------------------------------------"
curl -fsS -H "Accept: application/json" http://localhost:8761/eureka/apps | python3 -c '
import json, sys
data = json.load(sys.stdin)
apps = data.get("applications", {}).get("application", [])
for app in apps:
    instances = [i.get("instanceId") for i in app.get("instance", [])]
    print("  [UP] %-20s -> %s" % (app["name"], instances))
'

echo ""
echo "------------------------------------------------------------------------"
echo "  RUBRIC 2: ROBUST & SECURE JWT AUTHENTICATION + RBAC"
echo "------------------------------------------------------------------------"
NO_TOKEN_CODE=$(curl -s -o /dev/null -w "%{http_code}" "$GATEWAY/api/orders")
echo "  1) Request without JWT (GET /api/orders)         -> HTTP $NO_TOKEN_CODE (expected 401)"
test "$NO_TOKEN_CODE" -eq 401

BAD_TOKEN_CODE=$(curl -s -o /dev/null -w "%{http_code}" "$GATEWAY/api/orders" -H "Authorization: Bearer invalid.tampered.token")
echo "  2) Request with tampered JWT                     -> HTTP $BAD_TOKEN_CODE (expected 401)"
test "$BAD_TOKEN_CODE" -eq 401

RAND_SUFFIX=$(date +%s)
REG_JSON=$(curl -fsS -X POST "$GATEWAY/api/auth/register" \
  -H "Content-Type: application/json" \
  -d "{\"username\":\"rev2user_$RAND_SUFFIX\",\"email\":\"rev2_$RAND_SUFFIX@cravedash.test\",\"password\":\"Pass@123\",\"fullName\":\"Review Two User\",\"role\":\"CUSTOMER\"}")
echo "$REG_JSON" | python3 -c '
import json,sys
d = json.load(sys.stdin)["data"]
print("  3) Register new user (%s) -> token issued, welcomeEmailStatus=%s" % (d["user"]["username"], d["welcomeEmailStatus"]))
'

CUST_LOGIN=$(curl -fsS -X POST "$GATEWAY/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"usernameOrEmail":"customer1","password":"Customer@123"}')
CUSTOMER_TOKEN=$(echo "$CUST_LOGIN" | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["accessToken"])')
CUSTOMER_REFRESH=$(echo "$CUST_LOGIN" | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["refreshToken"])')

OWNER_TOKEN=$(curl -fsS -X POST "$GATEWAY/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"usernameOrEmail":"owner1","password":"Owner@123"}' | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["accessToken"])')

ADMIN_TOKEN=$(curl -fsS -X POST "$GATEWAY/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"usernameOrEmail":"admin","password":"Admin@123"}' | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["accessToken"])')

DRIVER_TOKEN=$(curl -fsS -X POST "$GATEWAY/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"usernameOrEmail":"driver1","password":"Driver@123"}' | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["accessToken"])')

curl -fsS "$GATEWAY/api/auth/validate" -H "Authorization: Bearer $CUSTOMER_TOKEN" | python3 -c '
import json,sys
d = json.load(sys.stdin)["data"]
print("  4) Validate JWT (/api/auth/validate)             -> valid=%s, user=%s, role=%s" % (d["valid"], d["username"], d["role"]))
'

REFRESHED_TOKEN=$(curl -fsS -X POST "$GATEWAY/api/auth/refresh" \
  -H "Content-Type: application/json" \
  -d "{\"refreshToken\":\"$CUSTOMER_REFRESH\"}" | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["accessToken"])')
echo "  5) Refresh token rotation (/api/auth/refresh)    -> new JWT issued (len=${#REFRESHED_TOKEN})"

REUSE_CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "$GATEWAY/api/auth/refresh" \
  -H "Content-Type: application/json" \
  -d "{\"refreshToken\":\"$CUSTOMER_REFRESH\"}")
echo "  6) Reusing revoked refresh token                 -> HTTP $REUSE_CODE (expected 409/401)"
test "$REUSE_CODE" -ge 400

RBAC_CODE=$(curl -s -o /dev/null -w "%{http_code}" "$GATEWAY/api/auth/users" -H "Authorization: Bearer $CUSTOMER_TOKEN")
echo "  7) RBAC: CUSTOMER accessing ADMIN /api/auth/users -> HTTP $RBAC_CODE (expected 403)"
test "$RBAC_CODE" -eq 403

ADMIN_USERS_COUNT=$(curl -fsS "$GATEWAY/api/auth/users" -H "Authorization: Bearer $ADMIN_TOKEN" | python3 -c 'import json,sys; print(len(json.load(sys.stdin)["data"]))')
echo "  8) RBAC: ADMIN accessing /api/auth/users         -> HTTP 200 ($ADMIN_USERS_COUNT users)"

echo ""
echo "------------------------------------------------------------------------"
echo "  RUBRIC 3A: 100% CRUD ON RESTAURANT & MENU SERVICE"
echo "------------------------------------------------------------------------"
NEW_REST_ID=$(curl -fsS -X POST "$GATEWAY/api/restaurants" \
  -H "Authorization: Bearer $OWNER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"name":"Review2 Bistro","cuisineType":"Fusion","description":"Live CRUD demo","address":"10 Tech Park","city":"Vijayawada","phone":"+91-9999900000","deliveryTimeMinutes":20,"open":true}' \
  | python3 -c 'import json,sys; d=json.load(sys.stdin)["data"]; print(d["id"])')
echo "  [CREATE] POST   /api/restaurants                 -> Created id=$NEW_REST_ID"

curl -fsS "$GATEWAY/api/restaurants/$NEW_REST_ID" | python3 -c '
import json,sys; d=json.load(sys.stdin)["data"]
print("  [READ]   GET    /api/restaurants/%s               -> %s (%s, open=%s)" % (d["id"], d["name"], d["city"], d["open"]))
'

curl -fsS -X PUT "$GATEWAY/api/restaurants/$NEW_REST_ID" \
  -H "Authorization: Bearer $OWNER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"name":"Review2 Bistro Updated","cuisineType":"Modern Fusion","description":"Updated via PUT","address":"10 Tech Park","city":"Vijayawada","phone":"+91-9999900000","deliveryTimeMinutes":18,"open":true}' \
  | python3 -c 'import json,sys; d=json.load(sys.stdin)["data"]; print("  [UPDATE] PUT    /api/restaurants/%s               -> %s (ETA=%sm)" % (d["id"], d["name"], d["deliveryTimeMinutes"]))'

NEW_ITEM_ID=$(curl -fsS -X POST "$GATEWAY/api/restaurants/$NEW_REST_ID/menu" \
  -H "Authorization: Bearer $OWNER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"name":"Signature Bowl","description":"Chef special","category":"Mains","price":299.00,"available":true,"stockQuantity":20,"vegetarian":true,"preparationTimeMinutes":12}' \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["id"])')

curl -fsS -X PATCH "$GATEWAY/api/restaurants/$NEW_REST_ID/menu/$NEW_ITEM_ID/availability" \
  -H "Authorization: Bearer $OWNER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"available":true,"stockQuantity":35}' \
  | python3 -c 'import json,sys; d=json.load(sys.stdin)["data"]; print("  [PATCH]  PATCH  /menu/%s/availability            -> available=%s, stock=%s" % (d["id"], d["available"], d["stockQuantity"]))'

DEL_REST_CODE=$(curl -s -o /dev/null -w "%{http_code}" -X DELETE "$GATEWAY/api/restaurants/$NEW_REST_ID" -H "Authorization: Bearer $OWNER_TOKEN")
echo "  [DELETE] DELETE /api/restaurants/$NEW_REST_ID               -> HTTP $DEL_REST_CODE (expected 204)"
test "$DEL_REST_CODE" -eq 204

echo ""
echo "------------------------------------------------------------------------"
echo "  RUBRIC 3B: 100% CRUD ON ORDER SERVICE WITH LIVE LOAD BALANCING"
echo "------------------------------------------------------------------------"
echo "  Load Balancing Check (4 consecutive calls to /api/orders/instance-info):"
for i in 1 2 3 4; do
  INST=$(curl -fsS "$GATEWAY/api/orders/instance-info" \
    -H "Authorization: Bearer $CUSTOMER_TOKEN" | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["instanceId"])')
  echo "    Call #$i -> served by $INST"
done

echo ""
echo "  Full Order CRUD Across Load-Balanced Replicas (Order -> Restaurant -> Payment):"
CREATE_RESP=$(curl -fsS -X POST "$GATEWAY/api/orders" \
  -H "Authorization: Bearer $CUSTOMER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"restaurantId":1,"deliveryAddress":"KL University Block C","specialInstructions":"Extra spicy","paymentMethod":"UPI","items":[{"menuItemId":1,"quantity":2},{"menuItemId":3,"quantity":1}]}')
ORDER_ID=$(echo "$CREATE_RESP" | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["id"])')
echo "$CREATE_RESP" | python3 -c '
import json,sys; r=json.load(sys.stdin); d=r["data"]
print("  [CREATE] POST   /api/orders                      -> id=%s (%s) | Total=INR %s | Payment=%s | Instance=%s" % (d["id"], d["orderNumber"], d["totalAmount"], d["paymentStatus"], r["serviceInstance"]))
'

curl -fsS "$GATEWAY/api/orders/$ORDER_ID" -H "Authorization: Bearer $CUSTOMER_TOKEN" | python3 -c '
import json,sys; r=json.load(sys.stdin); d=r["data"]
print("  [READ]   GET    /api/orders/%s                    -> status=%s | address=%s | Instance=%s" % (d["id"], d["status"], d["deliveryAddress"], r["serviceInstance"]))
'

curl -fsS -X PUT "$GATEWAY/api/orders/$ORDER_ID" \
  -H "Authorization: Bearer $CUSTOMER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"deliveryAddress":"KL University Hostel Block A","specialInstructions":"Call at main gate"}' | python3 -c '
import json,sys; r=json.load(sys.stdin); d=r["data"]
print("  [UPDATE] PUT    /api/orders/%s                    -> address=%s | Instance=%s" % (d["id"], d["deliveryAddress"], r["serviceInstance"]))
'

curl -fsS -X PATCH "$GATEWAY/api/orders/$ORDER_ID/status" \
  -H "Authorization: Bearer $OWNER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"status":"PREPARING","remarks":"Chef preparing order"}' | python3 -c '
import json,sys; r=json.load(sys.stdin); d=r["data"]
print("  [PATCH]  PATCH  /api/orders/%s/status             -> status=%s | Instance=%s" % (d["id"], d["status"], r["serviceInstance"]))
'

curl -fsS -X POST "$GATEWAY/api/orders/$ORDER_ID/cancel" \
  -H "Authorization: Bearer $CUSTOMER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"reason":"Demo compensating rollback"}' | python3 -c '
import json,sys; r=json.load(sys.stdin); d=r["data"]
print("  [CANCEL] POST   /api/orders/%s/cancel             -> status=%s | payment=%s | Instance=%s" % (d["id"], d["status"], d["paymentStatus"], r["serviceInstance"]))
'

DEL_ORDER_HEADERS=$(curl -s -D - -o /dev/null -X DELETE "$GATEWAY/api/orders/$ORDER_ID" -H "Authorization: Bearer $ADMIN_TOKEN")
DEL_ORDER_CODE=$(echo "$DEL_ORDER_HEADERS" | head -n 1 | awk '{print $2}')
DEL_ORDER_INST=$(echo "$DEL_ORDER_HEADERS" | grep -i "X-Handled-By-Instance" | awk '{print $2}' | tr -d '\r')
echo "  [DELETE] DELETE /api/orders/$ORDER_ID                    -> HTTP $DEL_ORDER_CODE | Instance=$DEL_ORDER_INST"
test "$DEL_ORDER_CODE" -eq 204

AFTER_DEL_CODE=$(curl -s -o /dev/null -w "%{http_code}" "$GATEWAY/api/orders/$ORDER_ID" -H "Authorization: Bearer $ADMIN_TOKEN")
echo "  [VERIFY] GET    /api/orders/$ORDER_ID after delete       -> HTTP $AFTER_DEL_CODE (expected 404)"
test "$AFTER_DEL_CODE" -eq 404

echo ""
echo "========================================================================"
echo "  ALL REVIEW-2 RUBRICS VERIFIED SUCCESSFULLY!"
echo "========================================================================"
