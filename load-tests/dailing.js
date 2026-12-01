import { check, sleep } from 'k6';
import { randomBytes } from 'k6/crypto';
import exec from 'k6/execution';
import http from 'k6/http';

const baseUrl = 'http://localhost:8080';
const users = Number(__ENV.USERS || '5');
if (![5, 10, 20, 50].includes(users)) {
  throw new Error('USERS must be 5, 10, 20, or 50.');
}

export const options = {
  scenarios: {
    dailing: {
      executor: 'constant-vus',
      vus: users,
      duration: '1m',
      gracefulStop: '30s',
    },
  },
  setupTimeout: '5m',
  teardownTimeout: '10m',
  thresholds: {
    'http_req_failed{phase:load}': ['rate<0.01'],
    'http_req_duration{phase:load}': ['p(95)<=500'],
    'checks{phase:load}': ['rate>0.99'],
    'http_reqs{phase:load,name:login}': ['count>0'],
    'http_reqs{phase:load,name:profile}': ['count>0'],
    'http_reqs{phase:load,name:couple}': ['count>0'],
    'http_reqs{phase:load,name:monthly_schedules}': ['count>0'],
    'http_reqs{phase:load,name:create_schedule}': ['count>0'],
    'http_reqs{phase:load,name:update_schedule}': ['count>0'],
    'http_reqs{phase:load,name:delete_schedule}': ['count>0'],
  },
};

const ok = http.expectedStatuses(200);
const noContent = http.expectedStatuses(204);
let accessToken;

function request(method, path, name, phase, body = null, token = null, expected = ok) {
  const headers = {};
  if (body !== null) headers['Content-Type'] = 'application/json';
  if (token) headers.Authorization = `Bearer ${token}`;

  return http.request(method, baseUrl + path, body === null ? null : JSON.stringify(body), {
    headers,
    tags: { name, phase },
    responseCallback: expected,
    redirects: 0,
    timeout: '5s',
  });
}

function json(response) {
  if (response.status !== 200 || !response.body) return null;
  try {
    return response.json();
  } catch {
    return null;
  }
}

function login(account, phase) {
  const response = request('POST', '/api/users/login', 'login', phase, {
    email: account.email,
    password: account.password,
  });
  const token = json(response)?.accessToken;
  const valid = typeof token === 'string' && token.length > 0;
  if (phase === 'load') {
    check(response, { 'login returns an access token': () => valid }, { phase });
  }
  return valid ? token : null;
}

function randomHex(length) {
  return Array.from(new Uint8Array(randomBytes(length)), (byte) =>
    byte.toString(16).padStart(2, '0'),
  ).join('');
}

function cleanup(accounts) {
  const remaining = [];
  for (const account of accounts) {
    const token = login(account, 'cleanup');
    if (!token) {
      remaining.push(account.email);
      continue;
    }
    const response = request(
      'DELETE', '/api/users/me', 'delete_account', 'cleanup', null, token, noContent,
    );
    if (response.status !== 204) remaining.push(account.email);
  }
  return remaining;
}

export function setup() {
  const accounts = [];
  const runId = randomHex(8);
  // Use the same Korean calendar date for writes and monthly lookups throughout the run.
  const date = new Date(Date.now() + 9 * 60 * 60 * 1000).toISOString().slice(0, 10);
  const [year, month] = date.split('-').map(Number);

  try {
    for (let index = 1; index <= users; index++) {
      const account = {
        email: `dailing-load-${runId}-${index}@example.test`,
        password: randomHex(16),
      };
      const response = request('POST', '/api/users/signup', 'signup', 'setup', {
        ...account,
        passwordConfirm: account.password,
        nickname: `LoadVU${index}`,
      });
      if (response.status === 200) {
        accounts.push(account);
        continue;
      }
      // A timeout or 5xx may have occurred after the server saved the account.
      if (response.status === 0 || response.status >= 500) accounts.push(account);
      throw new Error(`Signup request for ${account.email}: HTTP ${response.status}`);
    }
  } catch (error) {
    const remaining = cleanup(accounts);
    if (remaining.length) console.error(`Cleanup unconfirmed: ${remaining.join(', ')}`);
    throw error;
  }

  return { accounts, date, year, month };
}

function think(min, max) {
  sleep(min + Math.random() * (max - min));
}

const load = 'load';

function readMonthly(query, token) {
  const response = request('GET', query, 'monthly_schedules', load, null, token);
  const rows = json(response);
  check(response, { 'monthly schedules return an array': () => Array.isArray(rows) }, {
    phase: load,
  });
  return rows;
}

function changeSchedule(data, query, userId) {
  const { idInTest, iterationInScenario } = exec.vu;
  const payload = {
    title: `load-${idInTest}-${iterationInScenario}`,
    date: data.date,
    startTime: '10:00:00',
    endTime: '10:30:00',
    type: 'PERSONAL',
    repeatType: 'NONE',
  };
  const created = request('POST', '/api/schedules', 'create_schedule', load, payload, accessToken);
  if (!check(created, { 'schedule creation returns 200': (r) => r.status === 200 }, {
    phase: load,
  })) return;

  // Create returns an empty body. Resolve the ID from this account's monthly list.
  const rows = readMonthly(query, accessToken);
  const matches = Array.isArray(rows) ? rows.filter((row) =>
    row.userId === userId && row.title === payload.title && row.date === payload.date,
  ) : [];
  const id = matches.length === 1 ? matches[0].id : null;
  if (!check(id, { 'created schedule has one matching ID': Number.isSafeInteger }, {
    phase: load,
  })) return;

  const path = `/api/schedules/${id}`;
  think(1, 3);
  const updated = request(
    'PUT', path, 'update_schedule', load, { ...payload, memo: 'Updated in load test' }, accessToken,
  );
  check(updated, { 'schedule update returns 200': (r) => r.status === 200 }, { phase: load });

  think(1, 3);
  const deleted = request('DELETE', path, 'delete_schedule', load, null, accessToken);
  check(deleted, { 'schedule deletion returns 200': (r) => r.status === 200 }, { phase: load });
}

export default function (data) {
  const account = data.accounts[exec.vu.idInTest - 1];
  if (!account) exec.test.abort('This test requires one local k6 instance.');

  if (!accessToken) {
    think(0.2, 2);
    accessToken = login(account, load);
    if (!accessToken) {
      think(2, 4);
      return;
    }
    think(0.5, 1.5);
  }

  const user = json(request('GET', '/api/users/me', 'profile', load, null, accessToken));
  const ownsProfile = user?.email === account.email && Number.isSafeInteger(user.id);
  check(user, { 'profile belongs to this VU': () => ownsProfile }, { phase: load });

  think(0.7, 2);
  const couple = json(request('GET', '/api/couples/me', 'couple', load, null, accessToken));
  check(couple, { 'test account is unconnected': (r) => r?.connected === false }, { phase: load });

  think(0.7, 2);
  const query = `/api/schedules?year=${data.year}&month=${data.month}`;
  readMonthly(query, accessToken);

  if (ownsProfile && exec.vu.iterationInScenario % 4 === 0) {
    think(1, 3);
    changeSchedule(data, query, user.id);
  }
  think(2, 5);
}

export function teardown(data) {
  const remaining = cleanup(data.accounts);
  if (remaining.length) {
    throw new Error(`Cleanup unconfirmed: ${remaining.join(', ')}`);
  }
  console.log(`Deleted ${data.accounts.length} test accounts.`);
}
