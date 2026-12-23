// Runs the Blue Needle smoke suite: starts a backend, the Angular dev server,
// runs Cucumber against the UI, and stops everything again.
//
//   SMOKE_MODE=stubs (default)  family-ties' contract stubs in WireMock (docker-compose.stubs.yml)
//   SMOKE_MODE=real             family-ties (its own Docker Compose stack, from its prebuilt image) behind the reference MFA (mfe-adapter/reference-app)
import { spawn, spawnSync } from 'node:child_process';
import https from 'node:https';
import net from 'node:net';

const MODE = process.env.SMOKE_MODE || 'stubs';
const UI_URL = process.env.BLUE_NEEDLE_URL || 'http://localhost:4200';
const MFA_PORT = process.env.SMOKE_MFA_PORT || '8091';

const modes = {
  stubs: {
    proxyConfig: 'proxy.conf.json',
    up: () => run('docker', ['compose', '-f', 'docker-compose.stubs.yml', 'up', '-d', '--force-recreate']),
    down: () => run('docker', ['compose', '-f', 'docker-compose.stubs.yml', 'down', '-v']),
    ready: () => waitFor('family-ties stubs', () => httpOk('https://localhost:8443/__admin/mappings'), 60_000)
  },
  real: {
    proxyConfig: 'proxy.conf.real.json',
    up: () => {
      if (!process.env.SSL_KEYSTORE_PASSWORD) {
        throw new Error('SSL_KEYSTORE_PASSWORD must be set for the family-ties stack; see family-ties/setup-test-env.sh.');
      }
      // family-ties' image copies the boot jar that Gradle builds here, from Gradle's cache, instead of compiling it (#135).
      run('../family-ties/gradlew', ['-p', '../family-ties', ':app:bootJar']);
      run('docker', ['compose', '-f', '../family-ties/docker-compose.prebuilt.yml', 'up', '-d', '--build', 'app', 'postgres']);
      // The reference MFA in front of family-ties, without login or token exchange.
      background('reference MFA', '../mfe-adapter/gradlew', [
        '-p', '../mfe-adapter', ':reference-app:bootRun',
        `--args=--spring.profiles.active=local --server.port=${MFA_PORT}` +
          ' --mfe-adapter.microservice.base-url=http://localhost:8080' +
          ' --mfe-adapter.security.login.enabled=false --mfe-adapter.security.session.enabled=false' +
          ' --mfe-adapter.security.token-exchange.enabled=false --mfe-adapter.security.token-relay.enabled=false'
      ]);
    },
    down: () => run('docker', ['compose', '-f', '../family-ties/docker-compose.prebuilt.yml', 'down', '-v']),
    ready: async () => {
      await waitFor('family-ties', () => httpOk('http://localhost:8080/actuator/health'), 300_000);
      await waitFor('reference MFA', () => portOpen(Number(MFA_PORT)), 300_000);
    }
  }
};

const mode = modes[MODE];
if (!mode) {
  console.error(`Unknown SMOKE_MODE "${MODE}". Expected "stubs" or "real".`);
  process.exit(1);
}

const children = [];

function run(command, args) {
  const result = spawnSync(command, args, { stdio: 'inherit', env: process.env });
  if (result.status !== 0) {
    throw new Error(`${command} ${args.join(' ')} failed with exit code ${result.status}`);
  }
}

function background(name, command, args) {
  const child = spawn(command, args, { stdio: 'inherit', env: process.env, detached: true });
  child.on('exit', (code) => {
    if (code !== null && code !== 0) console.error(`${name} exited with code ${code}`);
  });
  children.push(child);
}

function stopBackground() {
  for (const child of children) {
    try {
      process.kill(-child.pid, 'SIGTERM');
    } catch {
      // already stopped
    }
  }
}

async function waitFor(name, check, timeoutMs) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    if (await check().catch(() => false)) return;
    await new Promise((resolve) => setTimeout(resolve, 1000));
  }
  throw new Error(`${name} did not become ready within ${timeoutMs} ms`);
}

function httpOk(url) {
  if (!url.startsWith('https://')) {
    return fetch(url).then((response) => response.ok);
  }
  return new Promise((resolve) => {
    const request = https.request(url, { method: 'GET', rejectUnauthorized: false }, (response) => {
      resolve((response.statusCode ?? 0) >= 200 && (response.statusCode ?? 0) < 400);
      response.resume();
    });
    request.on('error', () => resolve(false));
    request.end();
  });
}

function portOpen(port) {
  return new Promise((resolve) => {
    const socket = net.connect(port, 'localhost', () => {
      socket.end();
      resolve(true);
    });
    socket.on('error', () => resolve(false));
  });
}

let failure;
try {
  run('npm', ['run', 'smoke:browser']);
  mode.up();
  await mode.ready();
  background('Angular dev server', 'npx', ['ng', 'serve', '--proxy-config', mode.proxyConfig, '--port', new URL(UI_URL).port]);
  await waitFor('Angular dev server', () => httpOk(UI_URL), 180_000);
  run('npm', ['run', 'smoke:test:run']);
} catch (error) {
  failure = error;
} finally {
  stopBackground();
  try {
    mode.down();
  } catch (downError) {
    failure ??= downError;
  }
}

if (failure) {
  console.error(failure.message);
  process.exit(1);
}
console.log('Smoke test finished successfully.');
