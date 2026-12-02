import { buildApp } from './app.js';
import { env } from './config/env.js';
import { pool } from './database/pool.js';
import { outboxWorker } from './workers/outbox.worker.js';

async function start() {
  const app = await buildApp();

  let shuttingDown = false;
  const shutdown = async (signal: string) => {
    if (shuttingDown) return;
    shuttingDown = true;
    const hardTimer = setTimeout(() => {
      app.log.error({ signal }, 'Forced exit after graceful shutdown timeout');
      process.exit(1);
    }, 10_000);
    hardTimer.unref();

    app.log.info({ signal }, 'Shutting down server and outbox worker...');
    try {
      await app.close();
      await outboxWorker.stop();
      await pool.end();
      process.exit(0);
    } catch (err) {
      app.log.error(err, 'Error during graceful shutdown');
      process.exit(1);
    }
  };

  process.on('SIGINT', () => void shutdown('SIGINT'));
  process.on('SIGTERM', () => void shutdown('SIGTERM'));

  try {
    await app.listen({ port: env.PORT, host: env.HOST });
    if (env.OUTBOX_WORKER_ENABLED === 'true') {
      outboxWorker.start();
    }
    console.log(`================================================================`);
    console.log(` ServicePro OS — Fastify Enterprise API Server running!        `);
    console.log(` Listening on: http://${env.HOST}:${env.PORT}                   `);
    console.log(` OpenAPI 3.1 Swagger Docs: http://${env.HOST}:${env.PORT}/docs   `);
    console.log(` Health Check: http://${env.HOST}:${env.PORT}/health             `);
    console.log(`================================================================`);
  } catch (err) {
    app.log.error(err);
    await outboxWorker.stop().catch(() => {});
    await pool.end().catch(() => {});
    process.exit(1);
  }
}

start().catch((err) => {
  console.error('Fatal server startup failure:', err);
  process.exit(1);
});
