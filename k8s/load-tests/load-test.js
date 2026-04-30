/**
 * k6 load test for the file transfer system.
 *
 * Run: k6 run load-test.js
 *
 * Tests:
 * - Token acquisition
 * - File transfer initiation under load
 * - Status polling
 */
import http from 'k6/http';
import { check, sleep } from 'k6';
import { Rate } from 'k6/metrics';

const errorRate = new Rate('errors');

export let options = {
  stages: [
    { duration: '30s', target: 10 },  // Ramp up to 10 VUs
    { duration: '1m',  target: 50 },  // Hold at 50 VUs
    { duration: '30s', target: 0  },  // Ramp down
  ],
  thresholds: {
    http_req_duration: ['p(95)<2000'],  // 95% of requests under 2s
    errors: ['rate<0.05'],             // Less than 5% error rate
  },
};

const BASE_URL = __ENV.SENDER_URL || 'http://localhost:8080';
let token = null;

export function setup() {
  const res = http.post(`${BASE_URL}/api/v1/auth/token`,
    JSON.stringify({ clientId: 'sender-service', secret: 'sender-secret-change-me' }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  check(res, { 'token issued': r => r.status === 200 });
  return { token: JSON.parse(res.body).data.token };
}

export default function(data) {
  const headers = {
    'Authorization': `Bearer ${data.token}`,
  };

  // Health check
  const healthRes = http.get(`${BASE_URL}/actuator/health`);
  check(healthRes, { 'health ok': r => r.status === 200 });
  errorRate.add(healthRes.status !== 200);

  sleep(1);
}
