# Runners

| Item | Value |
|---|---|
| Manager | runner-manager (mena97villalobos/self-hosted-manager) |
| Runner on the NAS | `theframer-1`, created 2026-12-19. LIGHT: nothing uses Docker. Set to stopped when this was last checked (2026-12-25), like most NAS runners |
| Runner on the desk | `theframer-desk`, created 2026-12-24. DOCKER tier and 5 GiB, like every other desk runner. It takes jobs while the desktop is free |
| Mode | on demand |
| Spill | GitHub-hosted `ubuntu-24.04` when no runner here is free for 5 minutes |

No job is gated off: there are no iOS or macOS targets yet. Adding iOS means a job gated on `vars.MAC_RUNNER == 'true'`.

Every job picks its runner with one expression:

```yaml
runs-on: ${{ vars.RUNNER_PREFERENCE == 'github' && fromJSON('["ubuntu-24.04"]') || fromJSON('["self-hosted","Linux","X64","runnermgr"]') }}
```

`gh variable set RUNNER_PREFERENCE --body github --repo mena97villalobos/TheFramer` sends the jobs to GitHub-hosted
runners and `gh variable delete RUNNER_PREFERENCE --repo mena97villalobos/TheFramer` brings them back. The manager sets
and deletes `github` by itself while it spills.

## What `ci.yml` runs

One job, `check`. `.github/scripts/ci-plan.sh` picks the tier.

| Trigger | Tier | `scripts/check.sh` | Tasks |
|---|---|---|---|
| Non-draft pull request | gate | `gate` | `detektAll`; `:shared:testAndroidHostTest :androidApp:testDebugUnitTest` |
| `main`, a manual run, a `renovate/` branch, or a pull request that changes the build or `.github/` | full | `gate`, then `rest` | `:androidApp:assembleDebug`; `:androidApp:lintDebug` |

- The runner image has Android platform 37.0 and gradle-platform compiles against 37.1 (since 2026.12.6):
  `.github/scripts/android-sdk.sh` installs it when it is missing.
- Packages token: klave grant `theframer-packages` (`shared/gpr-user`, `shared/gpr-token`; `main`, `refs/pull/*` and
  `v*` tags; `ci.yml` and `release.yml`). A manual run on another branch stops at the fetch.
- No signing material on pull requests: the grant `theframer-release` admits only `release.yml` on `refs/tags/v*`.

## What `release.yml` runs

A `vX.Y.Z` tag on a commit of `main` where `ci.yml`'s full tier succeeded. One job: the version from the tag, the
commit-on-main and full-tier checks, the signed release APK (one Gradle worker, 1.5 GB heap), its version read back
with `aapt2`, then `appdist-upload` to `APPDIST_GROUPS`. The signing key is fetched right before the build with
`export: false` and deleted right after. Release builds are not minified (no R8).

## Measured

| Where | Gate | Rest | Peak memory |
|---|---|---|---|
| The owner's Mac, warm Gradle home (2026-12-19, skeleton) | 9 s | 10 s | not measured |
