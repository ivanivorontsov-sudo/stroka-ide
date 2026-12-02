#!/usr/bin/env bash
# Повторяет сборку Gradle при сетевых сбоях (Chaquopy/pip/Maven: таймауты, обрывы, 5xx).
# Ошибки кода не повторяются: по логу ищутся только признаки сети.
set -uo pipefail
net='Could not (resolve|download|GET|HEAD)|Connection (reset|refused|timed out)|Read timed out|SocketTimeout|UnknownHost|Remote host terminated|Received status code 5[0-9][0-9]|Failed to download|pip.*(ReadTimeout|ConnectionError|HTTPSConnectionPool)|chaquopy.*(timed out|connection)'
for i in 1 2 3; do
  log=$(mktemp)
  ./gradlew --no-daemon -Dorg.gradle.internal.http.connectionTimeout=120000 -Dorg.gradle.internal.http.socketTimeout=120000 "$@" 2>&1 | tee "$log"
  rc=${PIPESTATUS[0]}
  [ "$rc" -eq 0 ] && exit 0
  if ! grep -Eqi "$net" "$log" || [ "$i" -eq 3 ]; then exit "$rc"; fi
  echo "::warning::Сетевой сбой при сборке (попытка $i из 3), повтор через $((i * 30)) с"
  sleep $((i * 30))
done
