import { createHash, randomBytes, timingSafeEqual } from 'node:crypto';
import { spawnSync } from 'node:child_process';
import { once } from 'node:events';
import { createServer } from 'node:http';

export const resource = 'https://mcp.structured.app/mcp';
const issuer = 'https://zgfbpcdjhiakkczmfldk.supabase.co/auth/v1';
const redirect = new URL('http://127.0.0.1:48765/oauth/callback');
const scope = 'email';
const keychainItem = ['-a', 'local-oauth', '-s', 'Structured on Wrist Phase 0'];

export async function requestJson(label, url, options) {
  let response;
  try {
    response = await fetch(url, { ...options, redirect: 'error', signal: AbortSignal.timeout(15000) });
  } catch {
    throw new Error(`${label}: network error or timeout`);
  }
  const body = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = body.error ?? body.error_code;
    const code = typeof error === 'string' && /^[a-z_0-9]+$/i.test(error) ? ` (${error})` : '';
    const failure = new Error(`${label}: HTTP ${response.status}${code}`);
    failure.oauthError = typeof error === 'string' ? error : undefined;
    throw failure;
  }
  return { body, status: response.status };
}

export async function discover() {
  const { body: metadata } = await requestJson('Protected resource discovery',
    'https://mcp.structured.app/.well-known/oauth-protected-resource');
  if (metadata.resource !== resource || !metadata.authorization_servers?.includes(issuer) ||
      !metadata.scopes_supported?.includes(scope)) {
    throw new Error('Protected resource metadata changed; check the server and requested scope.');
  }
  const { body: auth } = await requestJson('Authorization discovery',
    'https://zgfbpcdjhiakkczmfldk.supabase.co/.well-known/oauth-authorization-server/auth/v1');
  if (auth.issuer !== issuer || !auth.code_challenge_methods_supported?.includes('S256') ||
      !auth.token_endpoint_auth_methods_supported?.includes('none') ||
      !auth.grant_types_supported?.includes('authorization_code')) {
    throw new Error('Authorization metadata changed; check public-client PKCE support.');
  }
  for (const key of ['registration_endpoint', 'authorization_endpoint', 'token_endpoint']) {
    if (typeof auth[key] !== 'string' || !auth[key].startsWith(issuer + '/oauth/') ||
        new URL(auth[key]).origin !== new URL(issuer).origin) {
      throw new Error(`Unexpected OAuth metadata endpoint: ${key}`);
    }
  }
  return auth;
}

export function loadCredentials() {
  const result = spawnSync('/usr/bin/security', ['find-generic-password', ...keychainItem, '-w'],
    { encoding: 'utf8' });
  if (/could not be found/i.test(result.stderr ?? '')) return {};
  if (result.status !== 0) throw new Error('Could not read the macOS Keychain item.');
  try {
    return JSON.parse(result.stdout);
  } catch {
    throw new Error('The macOS Keychain item is invalid.');
  }
}

function saveCredentials(credentials) {
  const hex = Buffer.from(JSON.stringify(credentials)).toString('hex');
  const command = 'add-generic-password -U ' +
    '-a local-oauth -s "Structured on Wrist Phase 0" -X ' + hex;
  const result = spawnSync('/usr/bin/security', ['-i'], {
    input: command + '\n', encoding: 'utf8', stdio: ['pipe', 'ignore', 'ignore']
  });
  if (result.status !== 0 || JSON.stringify(loadCredentials()) !== JSON.stringify(credentials)) {
    throw new Error('Could not verify the macOS Keychain write.');
  }
}

async function register(auth) {
  const { body, status } = await requestJson('Dynamic client registration', auth.registration_endpoint, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      client_name: 'Structured on Wrist Phase 0',
      redirect_uris: [redirect.href],
      grant_types: ['authorization_code', 'refresh_token'],
      response_types: ['code'],
      token_endpoint_auth_method: 'none',
      scope
    })
  });
  if (typeof body.client_id !== 'string' || body.client_secret ||
      body.token_endpoint_auth_method !== 'none' || !body.redirect_uris?.includes(redirect.href)) {
    throw new Error('Registration did not return the expected public client and callback.');
  }
  const credentials = { clientId: body.client_id };
  saveCredentials(credentials);
  console.log(JSON.stringify({ registrationHttpStatus: status, publicClient: true, redirect: redirect.href }));
  return credentials;
}

async function exchange(auth, credentials, grant) {
  const { body } = await requestJson('Token endpoint', auth.token_endpoint, {
    method: 'POST',
    body: new URLSearchParams({ client_id: credentials.clientId, resource, ...grant })
  });
  if (typeof body.access_token !== 'string' || body.token_type?.toLowerCase() !== 'bearer') {
    throw new Error('Token endpoint did not return a bearer access token.');
  }
  const lifetime = Number(body.expires_in);
  const updated = {
    clientId: credentials.clientId,
    accessToken: body.access_token,
    refreshToken: body.refresh_token ?? credentials.refreshToken ?? null,
    expiresAt: Number.isFinite(lifetime) && lifetime > 0 ? Date.now() + lifetime * 1000 : null
  };
  saveCredentials(updated);
  console.log(JSON.stringify({
    grant: grant.grant_type,
    expiresInSeconds: updated.expiresAt ? lifetime : null,
    refreshTokenReturned: Boolean(body.refresh_token),
    refreshTokenRotated: grant.grant_type === 'refresh_token' && Boolean(
      body.refresh_token && body.refresh_token !== credentials.refreshToken)
  }));
  return updated;
}

export async function login(auth) {
  const existing = loadCredentials();
  const credentials = existing.clientId ? existing : await register(auth);
  const state = randomBytes(32).toString('base64url');
  const verifier = randomBytes(32).toString('base64url');
  const challenge = createHash('sha256').update(verifier).digest('base64url');
  const url = new URL(auth.authorization_endpoint);
  url.search = new URLSearchParams({
    client_id: credentials.clientId, redirect_uri: redirect.href, response_type: 'code',
    scope, state, code_challenge: challenge, code_challenge_method: 'S256', resource
  });
  const server = createServer();
  server.listen(Number(redirect.port), redirect.hostname);
  await once(server, 'listening').catch(() => {
    throw new Error('Could not bind the loopback callback on 127.0.0.1:48765.');
  });

  try {
    const callback = new Promise((resolve, reject) => {
      server.on('request', (req, res) => {
        res.setHeader('Cache-Control', 'no-store');
        res.setHeader('Referrer-Policy', 'no-referrer');
        res.setHeader('Content-Type', 'text/plain; charset=utf-8');
        if (req.method !== 'GET' || req.headers.host !== redirect.host || !req.url?.startsWith('/')) {
          res.writeHead(404).end('Not found.');
          return;
        }
        let incoming;
        try {
          incoming = new URL(req.url, redirect.origin);
        } catch {
          res.writeHead(400).end('Invalid callback.');
          return;
        }
        if (incoming.origin !== redirect.origin || incoming.pathname !== redirect.pathname) {
          res.writeHead(404).end('Not found.');
          return;
        }
        const returnedState = Buffer.from(incoming.searchParams.get('state') ?? '');
        const expected = Buffer.from(state);
        if (incoming.searchParams.getAll('state').length !== 1 ||
            returnedState.length !== expected.length || !timingSafeEqual(returnedState, expected)) {
          res.writeHead(400).end('Invalid OAuth state.');
          return;
        }
        const code = incoming.searchParams.get('code');
        const error = incoming.searchParams.get('error');
        if (error || !code || incoming.searchParams.getAll('code').length !== 1) {
          res.writeHead(400).end('Authorization was declined or unsuccessful. You can close this tab.');
          const safeCode = error && /^[a-z_0-9]+$/i.test(error) ? ` (${error})` : '';
          reject(new Error(`Authorization callback returned an error${safeCode}.`));
          return;
        }
        res.end('Authorization response received. You can close this tab.');
        resolve(code);
      });
      AbortSignal.timeout(600000).addEventListener('abort', () => reject(new Error('Browser sign-in timed out.')),
        { once: true });
    });
    const args = process.env.STRUCTURED_BROWSER ? ['-a', process.env.STRUCTURED_BROWSER] : [];
    const opened = spawnSync('/usr/bin/open', [...args, url.href], { stdio: 'ignore' });
    if (opened.status !== 0) throw new Error('Could not open the authorization page in the browser.');
    console.log('Opened Structured sign-in in the browser. Waiting for your approval there.');
    const code = await callback;
    return await exchange(auth, credentials, {
      grant_type: 'authorization_code', code, code_verifier: verifier, redirect_uri: redirect.href
    });
  } finally {
    server.close();
    server.closeAllConnections();
  }
}

export async function refresh(auth, credentials) {
  if (!credentials.refreshToken) throw new Error('No refresh token is stored; run login for browser authorization.');
  try {
    return await exchange(auth, credentials, { grant_type: 'refresh_token', refresh_token: credentials.refreshToken });
  } catch (error) {
    if (['invalid_grant', 'refresh_token_not_found', 'refresh_token_already_used'].includes(error.oauthError)) {
      throw new Error('The refresh grant was rejected. Run login to authorize again.');
    }
    throw error;
  }
}
