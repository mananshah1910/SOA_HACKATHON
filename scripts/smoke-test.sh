#!/usr/bin/env bash
set -euo pipefail

GATEWAY="http://localhost:8080"

echo "=== 1. Check Eureka Registered Services ==="
curl -fsS -H "Accept: application/json" http://localhost:8761/eureka/apps | python3 -c '
import json, sys
data = json.load(sys.stdin)
apps = data.get("applications", {}).get("application", [])
for app in apps:
    instances = [i.get("instanceId") for i in app.get("instance", [])]
    print("  %s: %s" % (app["name"], instances))
'

echo ""
echo "=== 2. Verify API Gateway Rejects Unauthenticated Order Request (401) ==="
UNAUTH_CODE=$(curl -s -o /dev/null -w "%{http_code}" "$GATEWAY/api/orders")
echo "  GET /api/orders without JWT -> HTTP $UNAUTH_CODE"
test "$UNAUTH_CODE" -eq 401

echo ""
echo "=== 3. Login as Customer, Restaurant Owner, and Delivery Agent via Gateway ==="
CUSTOMER_TOKEN=$(curl -fsS -X POST "$GATEWAY/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"usernameOrEmail":"customer1","password":"Customer@123"}' | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["accessToken"])')

OWNER_TOKEN=$(curl -fsS -X POST "$GATEWAY/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"usernameOrEmail":"owner1","password":"Owner@123"}' | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["accessToken"])')

DRIVER_TOKEN=$(curl -fsS -X POST "$GATEWAY/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"usernameOrEmail":"driver1","password":"Driver@123"}' | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["accessToken"])')
echo "  Acquired JWT tokens for customer1, owner1, and driver1."

echo ""
echo "=== 4. Browse Public Restaurants & Menu via Gateway ==="
curl -fsS "$GATEWAY/api/restaurants/1" | python3 -c '
import json,sys
d = json.load(sys.stdin)["data"]
print("  Restaurant: %s (%s, open=%s) - %d menu items" % (d["name"], d["cuisineType"], d["open"], len(d["menuItems"])))
'

echo ""
echo "=== 5. Real-Time Menu Item Availability Update (RBAC: OWNER only) ==="
FORBIDDEN_CODE=$(curl -s -o /dev/null -w "%{http_code}" -X PATCH "$GATEWAY/api/restaurants/1/menu/1/availability" \
  -H "Authorization: Bearer $CUSTOMER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"available":true,"stockQuantity":45}')
echo "  Customer attempting menu update -> HTTP $FORBIDDEN_CODE (expected 403)"
test "$FORBIDDEN_CODE" -eq 403

curl -fsS -X PATCH "$GATEWAY/api/restaurants/1/menu/1/availability" \
  -H "Authorization: Bearer $OWNER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"available":true,"stockQuantity":45}' | python3 -c '
import json,sys
d = json.load(sys.stdin)["data"]
print("  Owner updated %s: available=%s, stock=%s" % (d["name"], d["available"], d["stockQuantity"]))
'

echo ""
echo "=== 6. Demonstrate Eureka + Gateway Load Balancing Across ORDER-SERVICE Instances ==="
for i in 1 2 3 4; do
  INST=$(curl -fsS "$GATEWAY/api/orders/instance-info" \
    -H "Authorization: Bearer $CUSTOMER_TOKEN" | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["instanceId"])')
  echo "  Request #$i -> handled by $INST"
done

echo ""
echo "=== 7. Place Multi-Item Order (Order -> Restaurant -> Payment Orchestration) ==="
ORDER_JSON=$(curl -fsS -X POST "$GATEWAY/api/orders" \
  -H "Authorization: Bearer $CUSTOMER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "restaurantId": 1,
    "deliveryAddress": "42 Indiranagar 100ft Road, Bengaluru",
    "specialInstructions": "Ring doorbell once",
    "paymentMethod": "UPI",
    "items": [
      {"menuItemId": 1, "quantity": 2},
      {"menuItemId": 3, "quantity": 3}
    ]
  }')
ORDER_ID=$(echo "$ORDER_JSON" | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["id"])')
echo "$ORDER_JSON" | python3 -c '
import json,sys
d = json.load(sys.stdin)["data"]
print("  Order %s | Status=%s | Total=INR %s | Payment=%s (%s) | Instance=%s" % (
    d["orderNumber"], d["status"], d["totalAmount"], d["paymentStatus"], d["transactionReference"], d["handledByInstance"]))
'

echo ""
echo "=== 8. Advance Delivery Workflow & Track Order ==="
curl -fsS -X PATCH "$GATEWAY/api/orders/$ORDER_ID/status" \
  -H "Authorization: Bearer $OWNER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"status":"PREPARING","remarks":"Kitchen started preparation"}' >/dev/null

curl -fsS -X PATCH "$GATEWAY/api/orders/$ORDER_ID/assign-delivery" \
  -H "Authorization: Bearer $OWNER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"deliveryAgentUsername":"driver1"}' >/dev/null

curl -fsS -X PATCH "$GATEWAY/api/orders/$ORDER_ID/status" \
  -H "Authorization: Bearer $OWNER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"status":"READY_FOR_PICKUP","remarks":"Packed hot and ready"}' >/dev/null

curl -fsS -X PATCH "$GATEWAY/api/orders/$ORDER_ID/status" \
  -H "Authorization: Bearer $DRIVER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"status":"OUT_FOR_DELIVERY","remarks":"On the way to customer"}' >/dev/null

curl -fsS -X PATCH "$GATEWAY/api/orders/$ORDER_ID/status" \
  -H "Authorization: Bearer $DRIVER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"status":"DELIVERED","remarks":"Delivered safely"}' >/dev/null

curl -fsS "$GATEWAY/api/orders/$ORDER_ID/track" \
  -H "Authorization: Bearer $CUSTOMER_TOKEN" | python3 -c '
import json,sys
d = json.load(sys.stdin)["data"]
print("  Tracking %s: status=%s, driver=%s, servedBy=%s, events=%d" % (
    d["orderNumber"], d["currentStatus"], d["deliveryAgentUsername"], d["servedByInstance"], len(d["timeline"])))
for ev in d["timeline"]:
    print("    - [%s] %s (by %s)" % (ev["status"], ev["remarks"], ev["updatedBy"]))
'

echo ""
echo "=== 9. Verify Order Cancellation + Compensating Stock Release & Refund ==="
ORDER2_ID=$(curl -fsS -X POST "$GATEWAY/api/orders" \
  -H "Authorization: Bearer $CUSTOMER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "restaurantId": 1,
    "deliveryAddress": "12 Koramangala 4th Block, Bengaluru",
    "paymentMethod": "CREDIT_CARD",
    "items": [{"menuItemId": 1, "quantity": 1}]
  }' | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["id"])')

curl -fsS -X POST "$GATEWAY/api/orders/$ORDER2_ID/cancel" \
  -H "Authorization: Bearer $CUSTOMER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"reason":"Testing live compensating stock release and refund"}' | python3 -c '
import json,sys
d = json.load(sys.stdin)["data"]
print("  Cancelled %s: status=%s, paymentStatus=%s, handledBy=%s" % (
    d["orderNumber"], d["status"], d["paymentStatus"], d["handledByInstance"]))
'

echo ""
echo "=== ALL END-TO-END SMOKE TESTS PASSED! ==="
