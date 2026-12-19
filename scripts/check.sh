#!/bin/bash
# Самопроверка системы «Музей: экскурсии». Запуск из папки проекта: ./scripts/check.sh
BASE="http://localhost:8080"
OK=0
FAIL=0

for s in visitors excursion-bookings notify; do
  code=$(curl -s -o /dev/null -w "%{http_code}" "$BASE/health/$s")
  if [ "$code" = "200" ]; then
    echo "[OK]   $s отвечает 200"
    OK=$((OK + 1))
  else
    echo "[FAIL] $s отвечает $code"
    FAIL=$((FAIL + 1))
  fi
done

ERRORS=$(docker compose logs 2>/dev/null | grep -c " ERROR ")
echo "Строк с ERROR в логах: $ERRORS"
echo "Итого: OK=$OK, FAIL=$FAIL"
