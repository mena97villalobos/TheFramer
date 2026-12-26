# Security

Please report a vulnerability privately, with **Report a vulnerability** on this repository's Security tab, and not in
a public issue. Only the newest release gets fixes.

## What to know about the design

- **The TV connection.** A Frame has a self-signed certificate, so the app cannot tell a real TV from a device that
  pretends to be it, and neither can the other clients of this API. Someone on your Wi-Fi who copies your TV's
  identity could receive the pairing token (it lets them control the TV) and the pictures you send. Use the app on a
  network you trust. Checking that the TV's certificate stays the one seen at pairing would close this; it waits for
  somebody to confirm that a Frame keeps its certificate.
- **What the unverified connection can reach.** Only the TV: its client follows no redirects, and pictures go to the
  address the app is connected to, whatever address a reply names. Museums and archives are only reached over verified
  HTTPS.
- **The pairing token** is in the app's private storage, is left out of backups and is blanked out in the log.
- **No keys in the app.** The Smithsonian's API is called with api.data.gov's public `DEMO_KEY`.

## Checking a download

Releases are built and signed by [release.yml](.github/workflows/release.yml) on GitHub's machines. With the GitHub CLI:

```bash
gh attestation verify TheFramer-<version>.apk --repo mena97villalobos/TheFramer
```

The signing certificate's SHA-256 is `966b4772f077ea0addfe707c1b9addcabb24ff1c9cf8d5cdb1b30ffeea065a55`
(`apksigner verify --print-certs`).
