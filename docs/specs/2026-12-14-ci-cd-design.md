# CI/CD for Emberdelve

**Status:** CI built. No releases yet, decided 2026-12-14.

The repository had no workflows. Both suites were run by hand on a Mac, so a red suite was found
by whoever ran it next. This spec records what runs automatically now, the defaults chosen for it,
and the release questions that are the owner's to answer before any CD is built.

## 1. What CI runs

`.github/workflows/ci.yml`, on every pull request, every push to `main`, and by hand.

| Job | Runs | Measured locally, 2026-12-14 |
|---|---|---|
| Server | `cd server && ./gradlew test` on Temurin 25 | 563 tests, ~35s warm |
| Client | `godot/test.sh` with Godot 4.7.2 headless on Linux | 346 tests, ~65s cold (two import passes) |
| Beads | every line of `.beads/issues.jsonl` is a JSON object with a unique `id` | 107 issues |

The three run in parallel. A pull request that pushes again cancels its previous run; `main`
never cancels, so every merge keeps its own verdict.

## 2. Defaults taken, and why

- **No path filters.** Docs-only pull requests run everything too. The whole run is about two
  minutes, and a filtered job that a branch rule later requires sits "pending" forever.
- **No secrets in CI.** The server suite must pass with no `.env`; the replayed fixture session is
  offline by design (AGENTS.md § Commands). A test that starts needing a Venice or ElevenLabs key
  fails CI, which is the right place to find out.
- **JDK 25 comes from `setup-java`.** `settings.gradle.kts` has no toolchain resolver, so Gradle
  cannot fetch one itself. Adding foojay would be the other fix; it is left alone.
- **Godot is pinned in the workflow** (`GODOT_VERSION`), fetched from the official GitHub release
  and cached. `project.godot` only names the minor version. Bump the env var with the engine.
- **The import cache is not cached.** `test.sh` imports twice on a cold checkout; caching `.godot/`
  would save ~20s and risk a stale import hiding a broken asset.
- **Linux runners only.** The client is developed on macOS. GUT runs headless with the dummy
  renderer, so the platform difference matters for exports, not for this suite.
- **Beads check is structural only.** It catches a hand-edit that broke the JSONL, not a
  semantically wrong issue. `bd` is not installed on the runner.
- **Actions pinned by major version**, not by commit SHA. Readable, and the repository has no
  secrets for a hijacked action to take. Revisit if release signing adds any.

## 3. Release and deploy — not yet

**Decided 2026-12-14: no releases yet.** Only the tests run. Release builds wait until a
milestone needs a build that someone other than the owner plays.

Nothing is packaged today (README: "it is not packaged"). Playing needs a server on JDK 25 with a
Venice key and a Godot client pointed at it, and there is no hosted server to deploy to. When a
release is wanted, these are the questions to settle, in the order they decide each other:

1. **What triggers a release.** A pushed `v*` tag building a GitHub Release was the recommended
   shape, or a build on every merge to `main`.
2. **Which platforms the client exports for.** Export needs `export_presets.cfg` committed (it is
   gitignored now) and Godot's export templates on the runner.
3. **Signing.** An unsigned macOS build has to be opened past Gatekeeper by hand. Signing and
   notarising needs a paid Apple Developer account and its certificates as repository secrets.
4. **How the server ships.** `./gradlew installDist` gives a launcher that needs JDK 25 on the
   machine; a `jlink` image bundles its own runtime and is per platform.

## 4. Branch protection — open

Whether the three CI jobs become required checks on `main` is a repository setting, not a file,
and is the owner's call once this workflow is on `main` (GitHub only offers a check as required
after it has run there).
