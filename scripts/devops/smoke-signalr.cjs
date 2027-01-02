// The access token is passed on stdin and is never logged.
const { createRequire } = require('node:module');
const { resolve } = require('node:path');
const { createInterface } = require('node:readline');
const frontendRequire = createRequire(resolve(__dirname, '../../frontend/web-angular/package.json'));
const { HubConnectionBuilder, LogLevel } = frontendRequire('@microsoft/signalr');

async function main() {
  const input = createInterface({ input: process.stdin });
  const line = await new Promise(resolveLine => input.once('line', resolveLine));
  input.close();
  const { url, token, shipmentId } = JSON.parse(line);
  const connection = new HubConnectionBuilder()
    .withUrl(url + '/hubs/tracking', { accessTokenFactory: () => token })
    .configureLogging(LogLevel.None).build();
  let timer;
  const received = new Promise(resolveEvent => {
    connection.on('PositionUpdated', payload => {
      if (payload?.shipmentId?.toLowerCase() === shipmentId.toLowerCase()) resolveEvent(true);
    });
    timer = setTimeout(() => resolveEvent(false), 30000);
  });
  try {
    await connection.start();
    console.log('READY');
    if (!(await received)) throw new Error('timeout');
    console.log('POSITION_RECEIVED');
  } finally {
    clearTimeout(timer);
    await connection.stop();
  }
}

main().catch(() => { console.error('SignalR indisponible ou délai dépassé'); process.exitCode = 1; });
