# Certificate-protected web client

The Pages deployment rejects requests without a verified client certificate, but a valid certificate has not succeeded on its custom domain. It is not ready for iPhone use.

The Worker configuration reuses the same certificate gate and assets. `run_worker_first: true` is required: without it static files may bypass authentication. Public workers.dev and preview URLs are disabled. `_worker.js` and `_routes.json` are excluded from the Worker asset upload.

## Build and check

```sh
python3 cloudflare/build-pages.py
node --test cloudflare/pages-worker.test.mjs
npx wrangler deploy --config cloudflare/wrangler.jsonc --dry-run
```

The configuration intentionally has no live routes yet. Add a route only after checking the existing help hostname, mTLS hostname configuration and rollback path. Never change apex, www or mail records for this deployment.

## Required live checks before delivery

- Bind only `help.digitaldopeadvisors.com/*` to the Worker with failure mode closed. Keep the Pages deployment blocked.
- Ensure the edge requests client certificates for that hostname.
- Test a valid identity, no certificate, invalid certificate, revoked certificate and wrong issuer, for HTML and script assets.
- Confirm the route cannot serve assets directly after Worker quota exhaustion.
- Keep `help.sluus.nl` blocked until its edge also requests and validates the personal certificate. External DNS pointing at Pages does not achieve this.
- Verify existing apex/www websites and email DNS remain unchanged.
- Generate personal profiles privately and test Safari plus home-screen webclip certificate selection on a real iPhone. A Firebase login is still required.

No claim of working certificate access is justified by the local unit tests alone.
