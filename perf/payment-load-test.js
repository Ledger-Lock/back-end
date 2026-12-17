import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';

export const options = {
  scenarios: {
    sustained_payments: {
      executor: 'constant-arrival-rate',
      rate: 100,
      timeUnit: '1s',
      duration: '60s',
      preAllocatedVUs: 120,
      maxVUs: 300,
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<500'],
    http_req_failed: ['rate<0.01'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:8080';
const USER_COUNT = 1500;
const RUN_ID = __ENV.RUN_ID || String(Date.now());

function userUuid(index) {
  const padded = String(index).padStart(12, '0');
  return `10000000-0000-0000-0000-${padded}`;
}

export default function () {
  const seq = exec.scenario.iterationInTest;
  const userIdx = (seq % USER_COUNT) + 1;
  const payerId = userUuid(userIdx);
  const idemKey = `k6-${RUN_ID}-${seq}`;

  const headers = {
    'Content-Type': 'application/json',
    'Idempotency-Key': idemKey,
    'X-Actor-Id': payerId,
    'X-Actor-Role': 'CUSTOMER',
  };
  if (__ENV.BEARER_TOKEN) {
    headers['Authorization'] = `Bearer ${__ENV.BEARER_TOKEN}`;
  }

  const payload = JSON.stringify({
    payerUserId: payerId,
    billerCode: 'ELECTROCO',
    serviceCategory: 'ELECTRICITY',
    billAmount: 10.00,
    customerIdentifier: '12345678',
  });

  const res = http.post(`${BASE_URL}/api/v1/payments`, payload, { headers });
  check(res, {
    'payment accepted or completed (201/200)': (r) => r.status === 201 || r.status === 200,
  });
}
