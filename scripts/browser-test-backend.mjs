import { spawn, spawnSync, execFileSync } from 'node:child_process';
import { createServer } from 'node:net';
import { mkdirSync, openSync, closeSync, readFileSync } from 'node:fs';
import { resolve, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';
import { randomBytes } from 'node:crypto';
import { setTimeout as delay } from 'node:timers/promises';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const mysqlImage = 'mysql:8.0.46@sha256:7dcddc01f13bab2f15cde676d44d01f61fc9f99fe7785e86196dfc07d358ae2b';
export const testBackendUrl = 'http://127.0.0.1:18080';
// V10 seeds this account in the disposable database, before bootstrap runs.
export const testAdmin = { email: 'admin@lyrashop.local', password: 'AdminPass1234' };
export const testPassword = 'E2eCustomerPass1234!';

async function freePort(port) {
  await new Promise((accept, reject) => {
    const server = createServer();
    server.once('error', () => reject(new Error(`E2E port ${port} is in use; no existing service will be reused.`)));
    server.listen(port, '127.0.0.1', () => server.close(accept));
  });
}

export async function testApi(path, { method = 'GET', body, token } = {}) {
  const response = await fetch(`${testBackendUrl}/api/v1${path}`, {
    method,
    headers: { ...(body ? { 'Content-Type': 'application/json' } : {}), ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(15000),
  });
  const text = await response.text();
  if (!response.ok) throw new Error(`${method} ${path}: ${response.status} ${text}`);
  return text ? JSON.parse(text) : null;
}

// Always creates a disposable database. It never reads .env or uses a caller's DB.
export async function startTestBackend(runtimeDirectory) {
  const dockerStatus = spawnSync('docker', ['info', '--format', '{{.ServerVersion}}'],
    { encoding: 'utf8', windowsHide: true, timeout: 10000 });
  if (dockerStatus.error || dockerStatus.status !== 0) {
    throw new Error('Docker is not ready. Start Docker Desktop (Linux containers), then run test:e2e again.');
  }
  await freePort(18080);
  await freePort(18081);
  mkdirSync(runtimeDirectory, { recursive: true });
  await new Promise((accept, reject) => {
    const child = spawn(process.platform === 'win32' ? 'cmd.exe' : './gradlew',
      process.platform === 'win32' ? ['/d', '/c', 'gradlew.bat', '--no-daemon', 'bootJar'] : ['--no-daemon', 'bootJar'],
      { cwd: root, stdio: 'inherit', windowsHide: true });
    child.once('error', reject);
    child.once('exit', code => code === 0 ? accept() : reject(new Error(`bootJar failed: ${code}`)));
  });
  const name = `lyrashop-browser-${process.pid}-${randomBytes(4).toString('hex')}`;
  const docker = args => execFileSync('docker', args, { encoding: 'utf8', windowsHide: true, stdio: ['ignore', 'pipe', 'pipe'], timeout: 120000 }).trim();
  let container;
  let backend;
  let log;
  const stop = async () => {
    if (backend && backend.exitCode === null) {
      const exited = new Promise(accept => backend.once('exit', accept));
      if (process.platform === 'win32') {
        // The Oracle javapath launcher may start a child JVM; terminate only
        // this spawned process tree, rather than leaving the test server alive.
        try { execFileSync('taskkill', ['/PID', String(backend.pid), '/T', '/F'], { windowsHide: true, stdio: 'ignore' }); }
        catch { backend.kill(); }
      } else backend.kill();
      await Promise.race([exited, delay(10000)]);
    }
    if (container) {
      try { docker(['stop', '--time', '3', container]); } catch { /* --rm may already have removed it. */ }
    }
    if (log !== undefined) closeSync(log);
  };
  try {
    console.log('Starting disposable browser-test MySQL...');
    container = docker(['run', '--rm', '-d', '--name', name, '--label', 'lyrashop.browser-test=true',
      '-p', '127.0.0.1::3306', '-e', 'MYSQL_DATABASE=lyrashop_browser', '-e', 'MYSQL_USER=lyrashop',
      '-e', 'MYSQL_PASSWORD=e2e-local-only', '-e', 'MYSQL_ROOT_PASSWORD=e2e-local-root-only', mysqlImage,
      '--character-set-server=utf8mb4', '--collation-server=utf8mb4_0900_ai_ci', '--default-time-zone=+00:00']);
    if (!/^[a-f0-9]{64}$/.test(container)) throw new Error('Unexpected test container ID');
    const port = docker(['port', container, '3306/tcp']).match(/127\.0\.0\.1:(\d+)/)?.[1];
    if (!port) throw new Error('Missing disposable MySQL port');
    let ready = false;
    for (let attempt = 0; attempt < 90; attempt++) {
      try {
        docker(['exec', container, 'mysql', '-h', '127.0.0.1', '-ulyrashop', '-pe2e-local-only', '-e', 'SELECT 1', 'lyrashop_browser']);
        ready = true;
        break;
      } catch { await delay(1000); }
    }
    if (!ready) throw new Error('Disposable MySQL did not become ready');

    const env = { ...process.env };
    for (const key of Object.keys(env)) {
      if (/^(SPRING_|DB_|MAIL_|SEPAY_|ORDER_|BOOTSTRAP_|JWT_|CORS_|SERVER_|MANAGEMENT_|NEWSLETTER_|EMAIL_VERIFICATION_|PASSWORD_RESET_|UPLOAD_|FLYWAY_|OPENAI_|GEMINI_|AI_CHAT_)/i.test(key)) delete env[key];
    }
    const args = [
      '-jar', resolve(root, 'build/libs/app.jar'), '--spring.config.location=classpath:/application.yml',
      '--spring.profiles.active=e2e', '--server.address=127.0.0.1', '--server.port=18080',
      '--app.support-chat.enabled=false', '--app.support-chat.api-key=',
      '--app.support-chat.gemini-api-key=',
      '--management.server.port=18081', '--management.server.address=127.0.0.1', '--management.health.mail.enabled=false',
      `--spring.datasource.url=jdbc:mysql://127.0.0.1:${port}/lyrashop_browser?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true`,
      '--spring.datasource.username=lyrashop', '--spring.datasource.password=e2e-local-only',
      '--spring.flyway.baseline-on-migrate=false', `--app.security.jwt.secret-base64=${randomBytes(32).toString('base64')}`,
      `--app.bootstrap.admin.email=${testAdmin.email}`, `--app.bootstrap.admin.password=${testAdmin.password}`,
      '--app.security.cors.allowed-origins=http://127.0.0.1:13000,http://127.0.0.1:15174',
      '--spring.mail.host=127.0.0.1', '--spring.mail.port=9', '--spring.mail.username=', '--spring.mail.password=',
      '--app.order-notifications.enabled=false', '--app.mail-outbox.initial-delay=24h',
      '--app.order.expiration-sweep-initial-delay=24h', '--app.uploads.cleanup-initial-delay=24h',
      '--app.sepay.api-poll-initial-delay=24h', '--app.sepay.api-token=', '--app.sepay.api-mode=',
      '--app.sepay.bank-code=VCB', '--app.sepay.account-number=0000000000', '--app.sepay.account-name=LYRA E2E TEST',
      '--app.sepay.demo-auto-confirm=false', '--app.sepay.webhook-secret=e2e-local-only',
      `--app.uploads.directory=${resolve(runtimeDirectory, 'uploads')}`,
    ];
    log = openSync(resolve(runtimeDirectory, 'backend.log'), 'w');
    const javaSettings = spawnSync('java', ['-XshowSettings:properties', '-version'], { encoding: 'utf8', windowsHide: true });
    const javaHome = javaSettings.stderr?.match(/^\s*java\.home\s*=\s*(.+)$/m)?.[1]?.trim();
    if (!javaHome) throw new Error('Cannot locate the Java runtime');
    backend = spawn(resolve(javaHome, 'bin', process.platform === 'win32' ? 'java.exe' : 'java'), args,
      { cwd: root, env, windowsHide: true, stdio: ['ignore', log, log] });
    let startError;
    backend.once('error', error => { startError = error; });
    for (let attempt = 0; attempt < 90; attempt++) {
      if (startError || backend.exitCode !== null) throw startError || new Error('Test backend exited during startup');
      try {
        const response = await fetch('http://127.0.0.1:18081/actuator/health/readiness', { signal: AbortSignal.timeout(1000) });
        if (response.ok && (await response.json()).status === 'UP') return { stop };
      } catch { /* Wait for Flyway and readiness. */ }
      await delay(1000);
    }
    throw new Error('Test backend did not become ready');
  } catch (error) {
    await stop();
    const logPath = resolve(runtimeDirectory, 'backend.log');
    if (log !== undefined) {
      try { console.error(readFileSync(logPath, 'utf8').split('\n').slice(-30).join('\n')); } catch { /* No log before Java starts. */ }
    }
    throw error;
  }
}

export async function seedBrowserCatalog() {
  const login = await testApi('/auth/login', { method: 'POST', body: testAdmin });
  const token = login.accessToken;
  const create = (path, body) => testApi(path, { method: 'POST', body, token });
  const category = await create('/admin/categories', { name: 'E2E Catalog', slug: 'e2e-catalog' });
  const products = [];
  for (let index = 0; index < 105; index++) {
    const code = String(index).padStart(3, '0');
    const product = await create('/admin/products', { name: `E2E product ${code}`, slug: `e2e-product-${code}`, basePrice: 155000, categoryId: category.id });
    const variant = await create(`/admin/products/${product.id}/variants`, { sku: `E2E-${code}`, size: 'M', color: 'Đen', price: 155000, stock: 20 });
    products.push({ ...product, variantId: variant.id });
  }
  const form = new FormData();
  form.append('file', new Blob([Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aH1sAAAAASUVORK5CYII=', 'base64')], { type: 'image/png' }), 'e2e.png');
  const imageResponse = await fetch(`${testBackendUrl}/api/v1/admin/products/${products[104].id}/images?primary=true`, {
    method: 'POST', headers: { Authorization: `Bearer ${token}` }, body: form,
  });
  if (!imageResponse.ok) throw new Error(`Test image upload: ${imageResponse.status} ${await imageResponse.text()}`);
  products[104].imageUrl = (await imageResponse.json()).url;
  return { products, category, admin: testAdmin, password: testPassword };
}
