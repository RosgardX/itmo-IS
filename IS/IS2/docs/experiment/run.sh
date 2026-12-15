#!/bin/bash
# Эксперимент: поведение проверки «прочитать — проверить — записать» на разных уровнях изоляции.
# Запуск: PSQL="psql -h localhost -U postgres -d is2_experiment" ./run.sh
PSQL=${PSQL:-psql}
cd "$(dirname "$0")"
q() { $PSQL -X -q -A -t "$@"; }

for level in "READ COMMITTED" "REPEATABLE READ" "SERIALIZABLE"; do
  echo "=== $level: две транзакции одновременно создают CAR «Лада» мощностью 120"
  q -f schema.sql
  q -v level="$level" -v x=10 -f session.sql > /tmp/a.out 2>&1 &
  q -v level="$level" -v x=20 -f session.sql > /tmp/b.out 2>&1 &
  wait
  echo "--- транзакция A:"; grep -v '^$' /tmp/a.out
  echo "--- транзакция B:"; grep -v '^$' /tmp/b.out
  echo "--- итог: зарегистрированных «Лада» в БД: $(q -c "select count(*) from vehicle where lower(name)=lower('Лада')")"
  echo
done

for level in "READ COMMITTED" "SERIALIZABLE"; do
  echo "=== $level: две транзакции одновременно ставят CAR в точку (50; 50)"
  q -f schema.sql
  q -v level="$level" -v name=Первая -f parking.sql > /tmp/a.out 2>&1 &
  q -v level="$level" -v name=Вторая -f parking.sql > /tmp/b.out 2>&1 &
  wait
  echo "--- транзакция A:"; grep -v '^$' /tmp/a.out
  echo "--- транзакция B:"; grep -v '^$' /tmp/b.out
  echo "--- итог: CAR в точке (50; 50): $(q -c "select count(*) from vehicle v join coordinates c on c.id=v.coordinates_id where c.x=50 and c.y=50")"
  echo
done

echo "=== READ COMMITTED без версии (ЛР1): два администратора меняют объект #1"
q -f schema.sql
q -v level="READ COMMITTED" -v delay=0 -v power=200 -f update_noversion.sql > /tmp/a.out 2>&1 &
q -v level="READ COMMITTED" -v delay=0.3 -v power=300 -f update_noversion.sql > /tmp/b.out 2>&1 &
wait
echo "--- администратор A:"; grep -v '^$' /tmp/a.out
echo "--- администратор B:"; grep -v '^$' /tmp/b.out
echo "--- итог: $(q -c "select 'enginepower=' || enginepower from vehicle where id=1") — изменения A молча потеряны"
echo

for level in "READ COMMITTED" "SERIALIZABLE"; do
  echo "=== $level: два администратора меняют объект #1 (оба видели версию 1)"
  q -f schema.sql
  q -v level="$level" -v delay=0 -v power=200 -f update.sql > /tmp/a.out 2>&1 &
  q -v level="$level" -v delay=0.3 -v power=300 -f update.sql > /tmp/b.out 2>&1 &
  wait
  echo "--- администратор A (UPDATE ... WHERE version = 1):"; grep -v '^$' /tmp/a.out
  echo "--- администратор B:"; grep -v '^$' /tmp/b.out || echo "(0 строк обновлено: версия устарела -> OptimisticLockException -> 409)"
  echo "--- итог: $(q -c "select 'enginepower=' || enginepower || ', version=' || version from vehicle where id=1")"
  echo
done
