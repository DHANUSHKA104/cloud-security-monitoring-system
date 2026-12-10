/**
 * CloudSec Monitor - Automated Browser Smoke Test (Edge CDP via puppeteer-core)
 * Visits every route as ADMIN, ANALYST, and VIEWER against an isolated preflight stack.
 * Checks:
 *  - Zero console.error, pageerror, unhandledrejection, or failed requests (except expected 403s)
 *  - Header title matches route and footer reads "CloudSec Monitor"
 *  - Rendered page hygiene (no NaN, undefined, Infinity, [object Object], or stale branding)
 *  - 5s dashboard polling pauses on hidden tab, survives token refresh, and never stacks duplicate intervals
 */

const fs = require('fs');
const path = require('path');

function loadPuppeteer() {
  const candidates = [
    'puppeteer-core',
    path.join(process.env.USERPROFILE || '', '.gemini', 'antigravity', 'brain', 'cd3b79ff-cfb6-4242-bba6-a7ccab4bcc87', 'scratch', 'node_modules', 'puppeteer-core'),
  ];
  for (const mod of candidates) {
    try {
      return require(mod);
    } catch (_) {
      // try next
    }
  }
  throw new Error('puppeteer-core module not found');
}

function loadEnv(projectRoot) {
  const env = {};
  const envPath = path.join(projectRoot, '.env');
  if (fs.existsSync(envPath)) {
    fs.readFileSync(envPath, 'utf8').split(/\r?\n/).forEach((line) => {
      const m = line.match(/^\s*([\w.-]+)\s*=\s*(.*)?\s*$/);
      if (m) {
        let v = (m[2] || '').trim();
        if ((v.startsWith('"') && v.endsWith('"')) || (v.startsWith("'") && v.endsWith("'"))) {
          v = v.slice(1, -1);
        }
        env[m[1]] = v;
      }
    });
  }
  return env;
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function parseArgs() {
  const args = process.argv.slice(2);
  const out = { baseUrl: 'http://127.0.0.1:15173', apiUrl: 'http://127.0.0.1:18080' };
  for (let i = 0; i < args.length; i++) {
    if (args[i] === '--base-url' && args[i + 1]) out.baseUrl = args[++i];
    if (args[i] === '--api-url' && args[i + 1]) out.apiUrl = args[++i];
  }
  return out;
}

const ROLE_ROUTES = [
  { path: '/dashboard', title: 'Dashboard', roles: ['ADMIN', 'ANALYST', 'VIEWER'] },
  { path: '/events', title: 'Log Explorer', roles: ['ADMIN', 'ANALYST', 'VIEWER'] },
  { path: '/alerts', title: 'Alert Workbench', roles: ['ADMIN', 'ANALYST', 'VIEWER'] },
  { path: '/incidents', title: 'Incidents', roles: ['ADMIN', 'ANALYST', 'VIEWER'] },
  { path: '/vulnerabilities', title: 'Vulnerabilities', roles: ['ADMIN', 'ANALYST', 'VIEWER'] },
  { path: '/risk', title: 'Risk Scoring', roles: ['ADMIN', 'ANALYST', 'VIEWER'] },
  { path: '/blocklist', title: 'Quarantine Blocklist', roles: ['ADMIN', 'ANALYST', 'VIEWER'] },
  { path: '/assets', title: 'Asset Inventory', roles: ['ADMIN', 'ANALYST', 'VIEWER'] },
  { path: '/knowledge-base', title: 'Knowledge Base', roles: ['ADMIN', 'ANALYST', 'VIEWER'] },
  { path: '/workflows', title: 'SLA & Workflows', roles: ['ADMIN', 'ANALYST', 'VIEWER'] },
  { path: '/profile', title: 'My Profile', roles: ['ADMIN', 'ANALYST', 'VIEWER'] },
  { path: '/users', title: 'User Management', roles: ['ADMIN'] },
];

async function verifyRole(browser, baseUrl, creds) {
  const context = await browser.createBrowserContext();
  const page = await context.newPage();

  const consoleErrors = [];
  const pageErrors = [];
  const badResponses = [];
  const failedRequests = [];
  let loggedIn = false;

  page.on('console', (msg) => {
    if (msg.type() === 'error') {
      const txt = msg.text();
      if ((!loggedIn || page.__allow401Once) && txt.includes('status of 401')) {
        return;
      }
      consoleErrors.push(txt);
    }
  });
  page.on('pageerror', (err) => pageErrors.push(err.message));
  page.on('requestfailed', (req) => {
    if (!req.url().includes('favicon')) {
      failedRequests.push(`${req.method()} ${req.url()}: ${req.failure()?.errorText || 'failed'}`);
    }
  });
  page.on('response', (res) => {
    const status = res.status();
    const url = res.url();
    // 401 is expected during expired-token refresh test or startup cookie probe; 403 expected only for negative checks
    if (status >= 400 && !page.__allow401Once && !(status === 401 && url.includes('/api/auth/refresh'))) {
      badResponses.push(`${status} ${res.request().method()} ${url}`);
    }
  });

  try {
    await page.evaluateOnNewDocument(() => {
      window.__unhandledRejections = [];
      window.addEventListener('unhandledrejection', (e) => {
        window.__unhandledRejections.push(String(e.reason));
      });
    });

    await page.goto(`${baseUrl}/login`, { waitUntil: 'networkidle2', timeout: 25000 });
    await page.waitForSelector('input[type="password"]', { timeout: 10000 });
    const emailInput = await page.$('input[type="email"], input[type="text"]');
    const passInput = await page.$('input[type="password"]');
    await emailInput.click({ clickCount: 3 });
    await emailInput.type(creds.email);
    await passInput.click({ clickCount: 3 });
    await passInput.type(creds.password);
    await page.click('button[type="submit"]');
    try {
      await page.waitForFunction(() => !window.location.pathname.includes('/login'), { timeout: 15000 });
    } catch (loginErr) {
      throw new Error(
        `[${creds.role}] Login did not redirect from ${page.url()}: ${loginErr.message}. ` +
        `Console=${consoleErrors.join('; ')} | FailedReq=${failedRequests.join('; ')} | BadRes=${badResponses.join('; ')}`
      );
    }
    await sleep(1200);
    loggedIn = true;

    for (const route of ROLE_ROUTES) {
      if (!route.roles.includes(creds.role)) continue;

      await page.goto(`${baseUrl}${route.path}`, { waitUntil: 'networkidle2', timeout: 20000 });
      await sleep(700);

      const inspection = await page.evaluate((expectedTitle) => {
        const header = document.querySelector('header');
        const footer = document.querySelector('footer');
        const headerText = header ? header.innerText : '';
        const footerText = footer ? footer.innerText : '';
        const bodyText = document.body ? document.body.innerText : '';
        return {
          pathname: window.location.pathname,
          headerText,
          footerText,
          hasExpectedTitle: headerText.includes(expectedTitle),
          hasFooterBrand: footerText.includes('CloudSec Monitor'),
          hasNaN: /\bNaN\b/.test(bodyText),
          hasUndefined: /\bundefined\b/.test(bodyText),
          hasInfinity: /\bInfinity\b/.test(bodyText),
          hasObjectObject: bodyText.includes('[object Object]'),
          hasStaleBrand: bodyText.includes('SentinelCore') || bodyText.includes('Simulated data & statistical breach forecast'),
          unhandledRejections: window.__unhandledRejections || [],
        };
      }, route.title);

      if (!inspection.hasExpectedTitle) {
        throw new Error(`[${creds.role}] Route ${route.path}: expected header title '${route.title}', got '${inspection.headerText}'`);
      }
      if (!inspection.hasFooterBrand) {
        throw new Error(`[${creds.role}] Route ${route.path}: footer missing 'CloudSec Monitor', got '${inspection.footerText}'`);
      }
      if (inspection.hasNaN || inspection.hasUndefined || inspection.hasInfinity || inspection.hasObjectObject) {
        throw new Error(`[${creds.role}] Route ${route.path}: bad rendered value detected (NaN=${inspection.hasNaN}, undefined=${inspection.hasUndefined}, Infinity=${inspection.hasInfinity}, object=${inspection.hasObjectObject})`);
      }
      if (inspection.hasStaleBrand) {
        throw new Error(`[${creds.role}] Route ${route.path}: stale branding or forbidden notice text detected`);
      }
      if (inspection.unhandledRejections.length > 0) {
        throw new Error(`[${creds.role}] Route ${route.path}: unhandled rejections: ${inspection.unhandledRejections.join('; ')}`);
      }

      // Exercise interactive controls on key pages
      if (creds.role === 'ADMIN') {
        if (route.path === '/workflows') {
          await page.evaluate(() => {
            for (const label of ['Escalation Ladder', 'Workflow Lifecycle', 'SLA Targets']) {
              const btn = Array.from(document.querySelectorAll('button')).find((b) => b.textContent.includes(label));
              if (btn) btn.click();
            }
          });
          await sleep(400);
        } else if (route.path === '/users') {
          await page.evaluate(() => {
            for (const label of ['Teams', 'Shifts', 'Users & Roles']) {
              const btn = Array.from(document.querySelectorAll('button')).find((b) => b.textContent.includes(label));
              if (btn) btn.click();
            }
          });
          await sleep(600);
        } else if (route.path === '/risk') {
          const hasRisk = await page.evaluate(() => document.body.innerText.includes('Factor Breakdown'));
          if (!hasRisk) {
            throw new Error('[ADMIN] Expected /risk page to render Factor Breakdown panel');
          }
        } else if (route.path === '/assets') {
          await page.evaluate(() => {
            const row = document.querySelector('tbody tr');
            if (row) row.click();
          });
          await sleep(500);
        }
      }
    }

    // Verify ADMIN-only route blocks VIEWER/ANALYST cleanly
    if (creds.role !== 'ADMIN') {
      await page.goto(`${baseUrl}/users`, { waitUntil: 'networkidle2', timeout: 15000 });
      await sleep(500);
      const restricted = await page.evaluate(() => {
        const txt = document.body ? document.body.innerText : '';
        return txt.includes('Access Restricted') || !window.location.pathname.endsWith('/users');
      });
      if (!restricted) {
        throw new Error(`[${creds.role}] Expected /users to block non-ADMIN role`);
      }
    }

    // For ADMIN: verify polling stability across route switches, hidden-tab pause, and 401 refresh recovery
    if (creds.role === 'ADMIN') {
      // Navigate back and forth without logging out (React Router links keep in-memory token intact)
      for (const p of ['/dashboard', '/alerts', '/events', '/dashboard']) {
        await page.evaluate((targetPath) => {
          const link = document.querySelector(`a[href="${targetPath}"]`);
          if (link) link.click();
        }, p);
        await sleep(600);
      }

      let overviewPolls = 0;
      const pollCounter = (req) => {
        if (req.url().includes('/api/dashboard/overview')) overviewPolls++;
      };
      page.on('request', pollCounter);
      await sleep(11000);
      if (overviewPolls < 1 || overviewPolls > 4) {
        throw new Error(`Expected 1..4 5s dashboard polls in 11s (no stacked intervals), observed ${overviewPolls}`);
      }

      // Simulate hidden tab -> polling should pause
      await page.evaluate(() => {
        Object.defineProperty(document, 'visibilityState', { value: 'hidden', configurable: true });
        document.dispatchEvent(new Event('visibilitychange'));
      });
      await sleep(1000);
      const hiddenStart = overviewPolls;
      await sleep(6500);
      const hiddenDelta = overviewPolls - hiddenStart;
      if (hiddenDelta > 0) {
        throw new Error(`Expected dashboard polling to pause when tab is hidden, observed ${hiddenDelta} polls`);
      }

      // Restore visibility & simulate a single expired access token 401 to verify refresh recovery
      page.off('request', pollCounter);
      await page.setRequestInterception(true);
      let injected401 = false;
      let sawRefresh = false;
      let sawRetried200 = false;
      page.__allow401Once = true;

      const interceptReqHandler = (req) => {
        if (!injected401 && req.url().includes('/api/dashboard/overview') && req.method() === 'GET') {
          injected401 = true;
          req.respond({
            status: 401,
            headers: {
              'Access-Control-Allow-Origin': baseUrl,
              'Access-Control-Allow-Credentials': 'true',
            },
            contentType: 'application/json',
            body: JSON.stringify({ code: 'UNAUTHENTICATED', message: 'Simulated token expiry' }),
          });
          return;
        }
        if (req.url().includes('/api/auth/refresh')) {
          sawRefresh = true;
        }
        req.continue();
      };
      const interceptResHandler = (res) => {
        if (injected401 && res.url().includes('/api/dashboard/overview') && res.status() === 200) {
          sawRetried200 = true;
        }
      };

      page.on('request', interceptReqHandler);
      page.on('response', interceptResHandler);

      await page.evaluate(() => {
        Object.defineProperty(document, 'visibilityState', { value: 'visible', configurable: true });
        document.dispatchEvent(new Event('visibilitychange'));
      });
      await sleep(7000);
      page.off('request', interceptReqHandler);
      page.off('response', interceptResHandler);
      await page.setRequestInterception(false);
      page.__allow401Once = false;

      if (!sawRefresh || !sawRetried200) {
        throw new Error(`Token refresh recovery failed on 401 (sawRefresh=${sawRefresh}, sawRetried200=${sawRetried200})`);
      }
    }

    if (consoleErrors.length > 0) {
      throw new Error(`[${creds.role}] Console errors: ${consoleErrors.join(' | ')}`);
    }
    if (pageErrors.length > 0) {
      throw new Error(`[${creds.role}] Page errors: ${pageErrors.join(' | ')}`);
    }
    if (failedRequests.length > 0) {
      throw new Error(`[${creds.role}] Failed requests: ${failedRequests.join(' | ')}`);
    }
    if (badResponses.length > 0) {
      throw new Error(`[${creds.role}] Unexpected >=400 responses: ${badResponses.join(' | ')}`);
    }

    console.log(`[PASS] ${creds.role}: all routes, headers, footer, value hygiene & lifecycle checks passed.`);
  } finally {
    await context.close();
  }
}

async function main() {
  const { baseUrl } = parseArgs();
  const projectRoot = path.resolve(__dirname, '..');
  const env = loadEnv(projectRoot);
  const password = env.DEV_SEED_PASSWORD || env.SIM_ADMIN_PASSWORD || '';
  if (!password) {
    throw new Error('DEV_SEED_PASSWORD / SIM_ADMIN_PASSWORD missing in .env');
  }

  const edgePath = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe';
  if (!fs.existsSync(edgePath)) {
    throw new Error(`Microsoft Edge executable not found at ${edgePath}`);
  }

  const puppeteer = loadPuppeteer();
  const browser = await puppeteer.launch({
    executablePath: edgePath,
    headless: 'new',
    defaultViewport: { width: 1440, height: 900 },
    args: ['--no-sandbox', '--disable-setuid-sandbox', '--disable-dev-shm-usage', '--disable-gpu'],
  });

  try {
    const accounts = [
      { role: 'ADMIN', email: env.SIM_ADMIN_EMAIL || 'admin@cloudsec.local', password },
      { role: 'ANALYST', email: 'alice.analyst@cloudsec.local', password },
      { role: 'VIEWER', email: 'ravi.kumar@cloudsec.local', password },
    ];
    for (const acc of accounts) {
      await verifyRole(browser, baseUrl, acc);
    }
    console.log('[+] Browser smoke verification passed for ADMIN, ANALYST, and VIEWER.');
  } finally {
    await browser.close();
  }
}

main().catch((err) => {
  console.error('[FAIL] Browser smoke:', err.message || err);
  process.exit(1);
});
