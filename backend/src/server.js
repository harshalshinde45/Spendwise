import { env, getSanitizedMongoUri } from './config/env.js';
import { createApp } from './app.js';
import { connectDatabase, disconnectDatabase } from './config/database.js';

const app = createApp();
let server = null;
let isShuttingDown = false;

async function shutdown(signal) {
  if (isShuttingDown) return;
  isShuttingDown = true;
  console.log(`\n[SpendWise Backend] Received ${signal}. Shutting down gracefully...`);

  const forceExitTimer = setTimeout(() => {
    console.error('[SpendWise Backend] Forced shutdown after 10s timeout.');
    process.exit(1);
  }, 10000);
  forceExitTimer.unref();

  try {
    if (server) {
      await new Promise((resolve) => server.close(resolve));
    }
    await disconnectDatabase();
    console.log('[SpendWise Backend] HTTP server and MongoDB connections closed cleanly.');
    process.exit(0);
  } catch (err) {
    console.error('[SpendWise Backend] Error during graceful shutdown:', err.message);
    process.exit(1);
  }
}

process.on('SIGTERM', () => shutdown('SIGTERM'));
process.on('SIGINT', () => shutdown('SIGINT'));

async function startServer() {
  console.log(`[SpendWise Backend] Initializing in ${env.NODE_ENV} mode...`);
  console.log(`[SpendWise Backend] Database target: ${getSanitizedMongoUri(env.MONGODB_URI)}`);

  // Connect to MongoDB BEFORE starting the HTTP listener so no auth/API requests arrive while DB is disconnected
  const connected = await connectDatabase(env.MONGODB_URI);
  if (!connected) {
    console.error(
      '[SpendWise FATAL ERROR]: Unable to connect to MongoDB on startup. Server will not accept requests until MONGODB_URI and Atlas network access are valid.'
    );
    process.exit(1);
  }

  server = app.listen(env.PORT, () => {
    console.log(`[SpendWise Backend] Server running in ${env.NODE_ENV} mode on port ${env.PORT} (http://localhost:${env.PORT})`);
    console.log(`[SpendWise Backend] Health endpoint: http://localhost:${env.PORT}/api/health`);
  });
}

startServer();
