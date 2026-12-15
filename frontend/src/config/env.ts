const rawApiBaseUrl = import.meta.env.VITE_API_BASE_URL;

if (!rawApiBaseUrl) {
  // Fallback to default if undefined in dev
  console.warn('VITE_API_BASE_URL environment variable is not defined, using http://localhost:8080/api');
}

function resolveApiBaseUrl(configuredUrl: string): string {
  if (typeof window === 'undefined') {
    return configuredUrl;
  }
  const pageHost = window.location.hostname;
  if (import.meta.env.DEV && (pageHost === '127.0.0.1' || pageHost === 'localhost')) {
    // Route dev browser API traffic through Vite's same-origin proxy to avoid Windows IPv6 localhost delays and cross-origin cookie issues
    return '/api';
  }
  if (pageHost !== '127.0.0.1' && pageHost !== 'localhost') {
    return configuredUrl;
  }
  try {
    const parsed = new URL(configuredUrl);
    if ((parsed.hostname === '127.0.0.1' || parsed.hostname === 'localhost') && parsed.hostname !== pageHost) {
      parsed.hostname = pageHost;
      return parsed.toString().replace(/\/$/, '');
    }
  } catch {
    // Keep configuredUrl if not a full URL
  }
  return configuredUrl;
}

export const ENV = {
  API_BASE_URL: resolveApiBaseUrl(rawApiBaseUrl || 'http://127.0.0.1:8080/api'),
  IS_DEV: import.meta.env.DEV,
  IS_PROD: import.meta.env.PROD,
} as const;
