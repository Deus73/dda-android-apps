const HOSTS = new Set(['help.digitaldopeadvisors.com', 'help.sluus.nl']);

function blocked(message, status) {
  return new Response(message, {
    status,
    headers: { 'Content-Type': 'text/plain; charset=utf-8', 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' }
  });
}

function issuerKey(value) {
  const key = String(value || '').replace(/:/g, '').toUpperCase();
  return /^[A-F0-9]{40}$/.test(key) ? key : '';
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (!HOSTS.has(url.hostname) || url.protocol !== 'https:') return blocked('Geen toegang via dit adres.', 403);
    const issuers = String(env.DDA_CLIENT_ISSUER_SKI || '').split(',').map(issuerKey).filter(Boolean);
    if (!issuers.length) return blocked('De beveiligde toegang wordt ingesteld. Probeer het later opnieuw.', 503);
    const cert = request.cf?.tlsClientAuth;
    if (!cert || cert.certPresented !== '1' || cert.certVerified !== 'SUCCESS' ||
        cert.certRevoked !== '0' || !issuers.includes(issuerKey(cert.certIssuerSKI))) {
      return blocked('Een geldig persoonlijk ASK FOR HELP-toegangscertificaat is vereist.', 403);
    }
    if (!['GET', 'HEAD'].includes(request.method)) return blocked('Methode niet toegestaan.', 405);
    const asset = await env.ASSETS.fetch(request);
    const response = new Response(asset.body, asset);
    response.headers.set('Cache-Control', 'no-store');
    response.headers.set('X-Content-Type-Options', 'nosniff');
    response.headers.set('Referrer-Policy', 'no-referrer');
    response.headers.set('X-Frame-Options', 'DENY');
    response.headers.set('Strict-Transport-Security', 'max-age=31536000');
    response.headers.set('Content-Security-Policy', "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob: https:; media-src 'self' blob: https:; connect-src 'self' https://identitytoolkit.googleapis.com https://securetoken.googleapis.com https://firestore.googleapis.com https://firebasestorage.googleapis.com; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'");
    return response;
  }
};
