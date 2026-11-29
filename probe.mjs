import { readSchedule, writeExperiment } from './experiments.mjs';
import { Client, StreamableHTTPClientTransport } from '@modelcontextprotocol/client';
import { discover, loadCredentials, login, refresh, resource } from './oauth.mjs';

const command = process.argv[2] ?? 'discover';

function output(value) {
  console.log(JSON.stringify(value, null, 2));
}

async function withClient(credentials, action) {
  if (!credentials.accessToken) throw new Error('Run login first.');
  const client = new Client({ name: 'structured-on-wrist-phase-0', version: '0.1.0' });
  const http = new Set();
  const rateLimitHeaders = new Set();
  const observedNotifications = new Set();
  for (const method of ['notifications/tools/list_changed', 'notifications/resources/list_changed',
    'notifications/resources/updated']) {
    client.setNotificationHandler(method, () => { observedNotifications.add(method); });
  }
  const transport = new StreamableHTTPClientTransport(new URL(resource), {
    requestInit: { headers: { Authorization: `Bearer ${credentials.accessToken}` } },
    fetch: async (input, init) => {
      const response = await fetch(input, { ...init, redirect: 'error' });
      const method = init?.method ?? 'GET';
      const contentType = method === 'GET' ? response.headers.get('content-type')?.split(';')[0] : null;
      http.add(`${method} ${response.status}${contentType ? ' ' + contentType : ''}`);
      for (const name of response.headers.keys()) {
        if (/^(x-)?ratelimit|^retry-after$/.test(name)) rateLimitHeaders.add(name);
      }
      return response;
    }
  });
  client.onerror = () => {};
  const started = performance.now();
  try {
    try {
      await client.connect(transport, { timeout: 15000 });
    } catch {
      const detail = [...http].join(', ');
      const failure = new Error(`MCP initialization failed${detail ? ' (' + detail + ')' : ''}.`);
      failure.unauthorized = http.has('POST 401');
      throw failure;
    }
    const data = await action(client, transport, Math.round(performance.now() - started));
    return { ...data, httpStatuses: [...http], rateLimitHeaders: [...rateLimitHeaders],
      observedNotifications: [...observedNotifications] };
  } finally {
    await client.close();
  }
}

async function inventory(client, transport, connectMs) {
  const capabilities = client.getServerCapabilities() ?? {};
  const result = {
    protocolVersion: client.getNegotiatedProtocolVersion(),
    server: client.getServerVersion(),
    capabilities,
    instructions: client.getInstructions(),
    sessionIdIssued: Boolean(transport.sessionId),
    connectMs
  };
  if (capabilities.tools) result.tools = (await client.listTools()).tools;
  if (capabilities.resources) {
    result.resources = (await client.listResources()).resources;
    result.resourceTemplates = (await client.listResourceTemplates()).resourceTemplates;
    if (result.resources.some(item => item.uri === 'structured://symbols')) {
      const symbols = await client.readResource({ uri: 'structured://symbols' });
      result.symbolsCatalogMediaTypes = symbols.contents.map(item => item.mimeType);
    }
  }
  if (capabilities.prompts) result.prompts = (await client.listPrompts()).prompts;
  return result;
}

try {
  if (command === 'discover') {
    const auth = await discover();
    output({ resource, issuer: auth.issuer, registrationEndpoint: auth.registration_endpoint,
      allowedScope: 'email', advertisedGrantTypes: auth.grant_types_supported });
  } else if (command === 'login') {
    output(await withClient(await login(await discover()), inventory));
  } else if (['inventory', 'refresh', 'read', 'disposable-test', 'disposable-cleanup'].includes(command)) {
    let credentials = loadCredentials();
    if (command === 'refresh' || (credentials.expiresAt && credentials.expiresAt <= Date.now() + 30000)) {
      credentials = await refresh(await discover(), credentials);
    }
    const action = async (client, transport, connectMs) => {
      if (command === 'read') {
        const { tools } = await client.listTools();
        const data = await readSchedule(client, tools);
        return { connectMs, ...data };
      }
      if (command === 'disposable-test' || command === 'disposable-cleanup') {
        return writeExperiment(client, command === 'disposable-cleanup');
      }
      return inventory(client, transport, connectMs);
    };
    let result;
    try {
      result = await withClient(credentials, action);
    } catch (error) {
      if (!error.unauthorized || command === 'refresh' || !credentials.refreshToken) throw error;
      const updated = await refresh(await discover(), credentials);
      result = await withClient(updated, action);
    }
    output(result);
  } else {
    throw new Error('Usage: npm run probe -- discover|login|inventory|refresh|read|disposable-test|disposable-cleanup');
  }
} catch (error) {
  console.error(error.constructor === Error ? error.message : 'MCP connection or protocol error.');
  process.exitCode = 1;
}
