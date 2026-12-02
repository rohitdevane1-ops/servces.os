import { spawn, spawnSync } from 'node:child_process';

function runStep(label, args) {
  console.log(`[startup] Running ${label}...`);
  const res = spawnSync(process.execPath, args, {
    stdio: 'inherit',
    env: process.env,
  });
  if (res.status !== 0) {
    console.error(`[startup] ${label} failed with exit code ${res.status}`);
    process.exit(res.status ?? 1);
  }
}

runStep('database migrations', ['dist/database/migrate.js', 'up']);

if (process.env.APP_DEMO_MODE === 'true') {
  runStep('demo sandbox seed', ['dist/database/seed-demo.js']);
} else if (process.env.AUTO_SEED_PROD === 'true') {
  runStep('clean production seed', ['dist/database/seed-production.js']);
}

console.log('[startup] Starting ServiceOS Fastify API server...');
const child = spawn(process.execPath, ['dist/index.js'], {
  stdio: 'inherit',
  env: process.env,
});

for (const sig of ['SIGTERM', 'SIGINT']) {
  process.on(sig, () => {
    if (!child.killed) {
      child.kill(sig);
    }
  });
}

child.on('exit', (code, signal) => {
  if (signal) {
    process.kill(process.pid, signal);
    return;
  }
  process.exit(code ?? 0);
});
