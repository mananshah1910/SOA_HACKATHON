#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOG_DIR="$ROOT_DIR/logs"
PID_FILE="$LOG_DIR/pids.txt"

mkdir -p "$LOG_DIR"
: > "$PID_FILE"

if [ -d "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
  export PATH="$JAVA_HOME/bin:$PATH"
fi

echo "Using Java: $(java -version 2>&1 | head -n 1)"

start_service() {
  local name="$1"
  local jar="$2"
  shift 2
  echo "Starting $name..."
  nohup java "$@" -jar "$jar" > "$LOG_DIR/$name.log" 2>&1 &
  local pid=$!
  echo "$name:$pid" >> "$PID_FILE"
}

wait_for_health() {
  local name="$1"
  local url="$2"
  local retries=45
  for i in $(seq 1 "$retries"); do
    if curl -fsS "$url" >/dev/null 2>&1; then
      echo "[UP] $name ($url)"
      return 0
    fi
    sleep 1
  done
  echo "[ERROR] $name failed to become healthy at $url"
  tail -n 30 "$LOG_DIR/$name.log" || true
  return 1
}

# Build jars if not already built
if [ ! -f "$ROOT_DIR/api-gateway/target/api-gateway-1.0.0.jar" ]; then
  echo "Building CraveDash microservices..."
  (cd "$ROOT_DIR" && mvn package -DskipTests -B)
fi

start_service "eureka-server" "$ROOT_DIR/eureka-server/target/eureka-server-1.0.0.jar"
wait_for_health "eureka-server" "http://localhost:8761/actuator/health"

rm -f "$LOG_DIR"/cravedash_order_db*
ORDER_DB_URL="jdbc:h2:file:$LOG_DIR/cravedash_order_db;AUTO_SERVER=TRUE;MODE=PostgreSQL"

start_service "auth-service" "$ROOT_DIR/auth-service/target/auth-service-1.0.0.jar"
start_service "payment-service" "$ROOT_DIR/payment-service/target/payment-service-1.0.0.jar"
start_service "restaurant-service" "$ROOT_DIR/restaurant-service/target/restaurant-service-1.0.0.jar"
start_service "order-service-1" "$ROOT_DIR/order-service/target/order-service-1.0.0.jar" -Dserver.port=8083 -Deureka.instance.instance-id=ORDER-SERVICE:8083 "-DSPRING_DATASOURCE_URL=$ORDER_DB_URL"
wait_for_health "order-service-1" "http://localhost:8083/actuator/health"
start_service "order-service-2" "$ROOT_DIR/order-service/target/order-service-1.0.0.jar" -Dserver.port=8085 -Deureka.instance.instance-id=ORDER-SERVICE:8085 "-DSPRING_DATASOURCE_URL=$ORDER_DB_URL"
start_service "api-gateway" "$ROOT_DIR/api-gateway/target/api-gateway-1.0.0.jar"

wait_for_health "auth-service" "http://localhost:8081/actuator/health"
wait_for_health "payment-service" "http://localhost:8084/actuator/health"
wait_for_health "restaurant-service" "http://localhost:8082/actuator/health"
wait_for_health "order-service-2" "http://localhost:8085/actuator/health"
wait_for_health "api-gateway" "http://localhost:8080/actuator/health"

echo "Waiting 12s for Eureka service registry & Gateway LoadBalancer cache sync..."
sleep 12

echo ""
echo "============================================================"
echo " CraveDash Microservices Cluster is LIVE!"
echo "============================================================"
echo " API Gateway:        http://localhost:8080"
echo " Eureka Dashboard:   http://localhost:8761"
echo " Auth Service:       http://localhost:8081"
echo " Restaurant Service: http://localhost:8082"
echo " Order Service #1:   http://localhost:8083"
echo " Order Service #2:   http://localhost:8085 (Load Balanced)"
echo " Payment Service:    http://localhost:8084"
echo "============================================================"
