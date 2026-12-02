import { check, sleep } from 'k6';
import { randomBytes } from 'k6/crypto';
import exec from 'k6/execution';
import http from 'k6/http';
import { Counter } from 'k6/metrics';

const baseUrl = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');
const deployed = baseUrl === 'https://dayring-server.onrender.com';
if (!/^http:\/\/(localhost|127\.0\.0\.1):8080$/.test(baseUrl) &&
    !(deployed && __ENV.ALLOW_DEPLOYED === 'true')) {
  throw new Error('Use localhost:8080 or explicitly authorize the Dayring deployment.');
}
const users = Number(__ENV.USERS || '5');
if (![1, 5, 10, 20, 30, 50].includes(users)) {
  throw new Error('USERS must be 1, 5, 10, 20, 30, or 50.');
}
const duration = __ENV.DURATION || '1m';
const protectedUser = 66;
const protectedEmail = 'test1@test.com';
const protectedSchedules = [70, 71];
const serverErrors = new Counter('dayring_server_errors');
const timeouts = new Counter('dayring_timeouts');
const protectionFailures = new Counter('dayring_protection_failures');
const metricTags = {
  readiness: ['render_readiness'],
  setup: ['signup'],
  load: ['login', 'profile', 'couple', 'monthly_schedules', 'create_schedule', 'update_schedule', 'delete_schedule'],
  cleanup: ['login', 'cleanup_profile', 'delete_account'],
};
const breakdown = {};
for (const [phase, names] of Object.entries(metricTags)) {
  breakdown[`http_reqs{phase:${phase}}`] = ['count>=0'];
  breakdown[`http_req_duration{phase:${phase}}`] = ['avg>=0'];
  breakdown[`http_req_failed{phase:${phase}}`] = ['rate>=0'];
  for (const name of names) {
    const tags = `{phase:${phase},name:${name}}`;
    breakdown[`http_reqs${tags}`] = [phase === 'load' ? 'count>0' : 'count>=0'];
    breakdown[`http_req_duration${tags}`] = ['avg>=0'];
    breakdown[`http_req_failed${tags}`] = ['rate>=0'];
  }
}

export const options = {
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
  scenarios: {
    dailing: {
      executor: 'constant-vus',
      vus: users,
      duration,
      gracefulStop: '30s',
    },
  },
  setupTimeout: '5m',
  teardownTimeout: '10m',
  thresholds: {
    ...breakdown,
    'http_req_failed{phase:load}': ['rate<0.01', { threshold: 'rate<0.05', abortOnFail: true, delayAbortEval: '10s' }],
    'http_req_duration{phase:load}': ['p(95)<=500', { threshold: 'p(95)<=3000', abortOnFail: true, delayAbortEval: '10s' }],
    'checks{phase:load}': ['rate>0.99'],
    'dayring_server_errors{phase:load}': [{ threshold: 'count<3', abortOnFail: true }],
    'dayring_timeouts{phase:load}': [{ threshold: 'count<3', abortOnFail: true }],
    dayring_protection_failures: ['count==0'],
  },
};

const ok = http.expectedStatuses(200);
const noContent = http.expectedStatuses(204);
let accessToken;

function request(method, path, name, phase, body = null, token = null, expected = ok) {
  const headers = {};
  if (body !== null) headers['Content-Type'] = 'application/json';
  if (token) headers.Authorization = `Bearer ${token}`;

  const response = http.request(method, baseUrl + path, body === null ? null : JSON.stringify(body), {
    headers,
    tags: { name, phase },
    responseCallback: expected,
    redirects: 0,
    timeout: phase === 'load' ? '5s' : '30s',
  });
  serverErrors.add(Number(response.status >= 500), { phase });
  timeouts.add(Number(response.error_code === 1050), { phase });
  return response;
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
    let token = login(account, 'cleanup');
    // A signup can finish on the server after the client has timed out.
    for (const delay of account.signupUnconfirmed ? [3, 6] : []) {
      if (token) break;
      sleep(delay);
      token = login(account, 'cleanup');
    }
    if (!token) {
      remaining.push(account.email);
      continue;
    }
    const profile = json(request('GET', '/api/users/me', 'cleanup_profile', 'cleanup', null, token));
    if (!ownsAccount(profile, account)) {
      protectionFailures.add(1);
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

function ownsAccount(profile, account) {
  return profile?.email === account.email && profile.email.toLowerCase() !== protectedEmail &&
    Number.isSafeInteger(profile.id) && profile.id !== protectedUser;
}

function waitForRender() {
  const unauthorized = http.expectedStatuses(401);
  const ready = () => request(
    'GET', '/api/users/me', 'render_readiness', 'readiness', null, null, unauthorized,
  ).status === 401;

  const deadline = Date.now() + 90_000;
  while (!ready()) {
    if (Date.now() >= deadline) throw new Error('Render did not return HTTP 401 during wake-up.');
    sleep(3);
  }
  sleep(30);
  for (let attempt = 0; attempt < 3; attempt++) {
    if (attempt > 0) sleep(2);
    if (!ready()) throw new Error('Render did not sustain three consecutive HTTP 401 responses.');
  }
}

export function setup() {
  const accounts = [];
  const runId = __ENV.RUN_ID || randomHex(8);
  if (!/^[a-f0-9]{16}$/.test(runId)) throw new Error('RUN_ID must be 16 lowercase hex characters.');
  console.log(`Run ID: ${runId}`);
  if (deployed) waitForRender();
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
      if (response.status === 0 || response.status >= 500) {
        accounts.push({ ...account, signupUnconfirmed: true });
      }
      throw new Error(`Signup request for ${account.email}: HTTP ${response.status}`);
    }
  } catch (error) {
    const remaining = cleanup(accounts);
    if (remaining.length) console.error(`Cleanup unconfirmed: ${remaining.join(', ')}`);
    throw error;
  }

  return { accounts, date, year, month, runId };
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
    title: `load-${data.runId}-${idInTest}-${iterationInScenario}`,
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
  if (protectedSchedules.includes(id)) {
    protectionFailures.add(1);
    exec.test.abort('Protected schedule encountered.');
  }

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
  const ownsProfile = ownsAccount(user, account);
  check(user, { 'profile belongs to this VU': () => ownsProfile }, { phase: load });
  if (!ownsProfile) {
    if (user) {
      protectionFailures.add(1);
      exec.test.abort('Unexpected account identity.');
    }
    think(2, 5);
    return;
  }

  think(0.7, 2);
  const couple = json(request('GET', '/api/couples/me', 'couple', load, null, accessToken));
  check(couple, { 'test account is unconnected': (r) => r?.connected === false }, { phase: load });

  think(0.7, 2);
  const query = `/api/schedules?year=${data.year}&month=${data.month}`;
  readMonthly(query, accessToken);

  if (exec.vu.iterationInScenario % 4 === 0) {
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
