// 저장소의 userCouponTest.js / productTopRankTest.js와 부하 조건이 같다.
// 두 원본 중 쿠폰 스크립트는 없는 주소(/api/users/{id}/coupons)를 부르고 있어 실제 주소로 고쳤다.
import http from 'k6/http';
import { check, sleep } from 'k6';

const T = {
  coupon: { vus: 100, url: () => `/api/coupons/${Math.floor(Math.random() * (Number(__ENV.USERS) || 10)) + 1}` },
  top:    { vus: 200, url: () => '/api/products/top' },
}[__ENV.TARGET];

export const options = {
  vus: Number(__ENV.VUS) || T.vus,
  duration: __ENV.DURATION || '30s',
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
};

// 앱에 IP당 분당 60회 제한(RateLimitFilter)이 있어, 요청마다 다른 사용자인 것처럼 IP를 바꿔 보낸다
const ip = () => `10.${__VU % 250}.${Math.floor(__ITER / 250) % 250}.${__ITER % 250}`;

export default function () {
  const res = http.get(`http://localhost:8080${T.url()}`, {
    headers: { 'X-Forwarded-For': ip() }, tags: { name: __ENV.TARGET },
  });
  check(res, { 'status 200, 데이터 있음': (r) => r.status === 200 && r.json('data.0') !== undefined });
  sleep(0.1);
}

export function handleSummary(data) {
  const d = data.metrics.http_req_duration.values, c = data.metrics.checks.values, r = data.metrics.http_reqs.values;
  const n = (x) => x.toFixed(1);
  const row = [__ENV.LABEL, r.count, n(r.rate), n(d.avg), n(d.med), n(d['p(95)']), n(d['p(99)']), n((1 - c.rate) * 100)].join(',');
  return { stdout: row + '\n', [`/results/${__ENV.LABEL}.json`]: JSON.stringify(data, null, 2) };
}
