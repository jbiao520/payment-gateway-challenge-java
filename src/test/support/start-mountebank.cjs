const { createApp } = require('mountebank');

async function start() {
  const host = '127.0.0.1';
  const app = await createApp({
    host,
    port: 0,
    allowInjection: true,
    log: { level: 'error', transports: { console: { format: 'simple' } } },
  });
  const server = app.listen(0, host, () => {
    process.stdout.write(`${server.address().port}\n`);
  });
  server.on('error', fail);
}

function fail(error) {
  console.error(error);
  process.exit(1);
}

process.stdin.resume();
process.stdin.on('end', () => process.exit(0));
start().catch(fail);
