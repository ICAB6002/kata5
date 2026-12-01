#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"

JAR=../fibonacci-service/target/fibonacci-service-1.0.jar
CONSUL=http://localhost:8500

docker compose up -d --wait

java -jar "$JAR" fib1-n1 localhost 8081 "$CONSUL" fibonacci_service_v1 &
java -jar "$JAR" fib1-n2 localhost 8082 "$CONSUL" fibonacci_service_v1 &
java -jar "$JAR" fib2-n1 localhost 8083 "$CONSUL" fibonacci_service_v2 &
java -jar "$JAR" fib2-n2 localhost 8084 "$CONSUL" fibonacci_service_v2 &

wait