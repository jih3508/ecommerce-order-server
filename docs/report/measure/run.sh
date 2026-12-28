#!/usr/bin/env bash
# 사용법: bash run.sh          (전체, 약 20분)
#         bash run.sh clean    (이 측정용 컨테이너와 데이터만 삭제)
# 준비물: Docker, JDK 17, Git Bash(Windows)
set -euo pipefail
export MSYS_NO_PATHCONV=1
cd "$(dirname "$0")"
DC="docker compose -f compose.yml"
ROUNDS=${ROUNDS:-3}; DURATION=${DURATION:-30s}
if [ "${1:-}" = clean ]; then $DC --profile tool down -v; rm -rf work; exit; fi

mkdir -p work/jars results
sql() { $DC exec -T mysql mysql -uroot -proot --default-character-set=utf8mb4 hhplus "$@" 2>/dev/null; }

build() {  # 현재 커밋으로 jar 두 개: 저장소 그대로 / @Cacheable 한 줄만 뺀 것
  rm -rf work/src; git clone -q "$(git rev-parse --show-toplevel)" work/src
  local f=work/src/server-java/src/main/java/kr/hhplus/be/server/application/product/ProductFacade.java
  ( cd work/src/server-java && sh ./gradlew -q bootJar ); cp work/src/server-java/build/libs/server-*.jar work/jars/with-cache.jar
  sed -i '/@Cacheable(value = "productRanks"/d' "$f"
  ( cd work/src/server-java && sh ./gradlew -q bootJar ); cp work/src/server-java/build/libs/server-*.jar work/jars/no-cache.jar
}

start_app() {  # $1 = with-cache | no-cache
  JAR=$1 $DC up -d --force-recreate --no-deps app >/dev/null 2>&1
  for _ in $(seq 90); do
    $DC exec -T kafka curl -sf localhost:8080/api/coupons/1 >/dev/null 2>&1 && return; sleep 2
  done
  echo "앱이 뜨지 않았습니다"; $DC logs --tail 40 app; exit 1
}

k6() {  # $1 = coupon | top, $2 = 이름, $3 = 시간, $4 = 동시 사용자 수(비우면 원래 조건)
  $DC run --rm -T -e VUS="${4:-}" -e TARGET="$1" -e LABEL="$2" -e DURATION="${3:-$DURATION}" k6 run -q /k6/load.js 2>/dev/null
}
warm() { k6 "$1" warmup 30s >/dev/null || true; rm -f results/warmup.json; }

explain() {  # $1 = 이름, $2 = 쿼리
  sql -e "EXPLAIN $2\G" > "results/explain-$1.txt"
  for i in $(seq 11); do printf 'EXPLAIN ANALYZE %s;\n' "$2"; done | sql -N -r > work/ea.txt
  cat work/ea.txt >> "results/explain-$1.txt"
  # 맨 위 단계의 끝 시각(ms) 10개 중 중앙값
  local m; m=$(grep -E '^-> ' work/ea.txt | sed -E 's/.*actual time=[0-9.e+-]+\.\.([0-9.e+-]+) rows.*/\1/' | tail -n +2 | sort -g | awk '{a[NR]=$1} END{print (a[int((NR+1)/2)]+a[int(NR/2)+1])/2}')
  echo "$1,$m" | tee -a results/sql.csv
}

echo "[1/5] 빌드"; [ -f work/jars/no-cache.jar ] || build
echo "[2/5] DB, Redis, Kafka 시작"; $DC up -d mysql redis kafka >/dev/null 2>&1
until sql -e 'select 1' >/dev/null; do sleep 2; done; sleep 5; until sql -e 'select 1' >/dev/null; do sleep 2; done
if [ "$(sql -N -e "select count(*) from information_schema.tables where table_schema='hhplus' and table_name='product_rank_composite'")" = 0 ]; then
  echo "      데이터 만드는 중"; sql < "$(git rev-parse --show-toplevel)/server-java/src/main/resources/sql/schema.sql"; sql < seed.sql >/dev/null
fi
sql -t -e "select (select count(*) from user_coupon) user_coupon, (select count(*) from product_rank) product_rank, (select count(*) from point) point" | tee results/rows.txt
{ date; git rev-parse HEAD; docker info --format 'Docker {{.ServerVersion}} / CPU {{.NCPU}} / Mem {{.MemTotal}} / {{.OperatingSystem}}'; echo "rounds=$ROUNDS duration=$DURATION"; } > results/environment.txt
# 앱은 '어제' 랭킹을 읽는다. 앱 컨테이너 시간대(UTC)를 기준으로 어제·오늘 키를 채운다
for d in "2 days ago" yesterday today; do
  $DC exec -T redis redis-cli zadd "product:rank:$(date -u -d "$d" +%Y%m%d)" 150 1 120 2 100 3 95 4 80 5 75 6 60 7 50 8 40 9 30 10 >/dev/null
done

echo "[3/5] SQL"; echo "name,median_ms" > results/sql.csv
for t in user_coupon_no_index user_coupon user_coupon_composite; do
  explain "$t" "SELECT * FROM $t WHERE user_id = 5 AND is_used = 0"; done
for t in product_rank_no_index product_rank product_rank_composite; do
  explain "$t" "SELECT * FROM $t WHERE rank_date = CURDATE() ORDER BY \`rank\` LIMIT 10"; done
for t in point_no_index point; do explain "$t" "SELECT * FROM $t WHERE user_id = 123"; done

H="label,requests,rps,avg_ms,p50_ms,p95_ms,p99_ms,fail_pct"
echo "[4/5] 쿠폰 조회 API: 인덱스 전/후를 번갈아 $ROUNDS번"; echo "$H" | tee results/api.csv
drop_idx() { sql -e "alter table user_coupon drop index uk_user_coupon, drop index idx_user_coupon_user_id"; }
add_idx()  { sql -e "alter table user_coupon add constraint uk_user_coupon unique (user_id, coupon_id), add index idx_user_coupon_user_id (user_id)"; }
start_app with-cache
for r in $(seq "$ROUNDS"); do
  drop_idx; warm coupon; k6 coupon "coupon-no-index-1user-$r" 10s 1 | tee -a results/api.csv; k6 coupon "coupon-no-index-$r" | tee -a results/api.csv
  add_idx;  warm coupon; k6 coupon "coupon-index-1user-$r" 10s 1 | tee -a results/api.csv;    k6 coupon "coupon-index-$r"    | tee -a results/api.csv
done

echo "[5/5] 인기 상품 API: 캐시 전/후를 번갈아 $ROUNDS번"
for r in $(seq "$ROUNDS"); do for v in no-cache with-cache; do
  $DC exec -T redis redis-cli del productRanks::today >/dev/null
  start_app $v; warm top; k6 top "top-$v-$r" | tee -a results/api.csv
done; done
$DC logs --tail 200 app > work/app.log 2>&1 || true
echo "끝. results 폴더에 원본이 있습니다. 정리: bash run.sh clean"
