# Releasing Pengu's Teams

Every push to `main` builds the mod and runs the checks; it never publishes anything. To publish, start the
**Release** workflow and pick **alpha**, **beta** or a full **release** from a dropdown. Other branches and pull
requests only build (the jar can be downloaded from the run's page for 14 days).

| Workflow | Runs on | Does |
|:--|:--|:--|
| [`build.yml`](../.github/workflows/build.yml) | pull requests, pushes to any branch except `main` | builds the jar, runs the checks, keeps the jar as a run artifact |
| [`release.yml`](../.github/workflows/release.yml) | pushes to `main` (build only), or by hand (Actions -> Release -> Run workflow) | builds and checks; by hand, also publishes the channel you picked |
| [`publish.yml`](../.github/workflows/publish.yml) | called by `release.yml` for the picked channel | final build, tag, GitHub release, CurseForge (+ Modrinth) upload |

## Versions

The version is never typed by hand. `mod_version` in [`gradle.properties`](../gradle.properties) is the base version,
e.g. `2.0.0`; the build puts the full version into the jar name, `neoforge.mods.toml` and the server log.

| You pick | Version | Git tag | GitHub | CurseForge |
|:--|:--|:--|:--|:--|
| `alpha` | `2.0.0-alpha.N` | `v2.0.0-alpha.N` | pre-release | Alpha |
| `beta` | `2.0.0-beta.N` | `v2.0.0-beta.N` | pre-release | Beta |
| `release` | `2.0.0` | `v2.0.0` | latest release | Release |

- **N** is counted from the git tags, separately for alpha and beta, and starts at 1 again for every new base version.
- Once `2.0.0` is released, the next ones are automatically `2.0.1-alpha.1`, `2.0.1-beta.1` and `2.0.1`; the full
  release of 2.0.1 writes `mod_version=2.0.1` back to `main`. To start a minor or major version, pick a bump (`minor` /
  `major`) when you run the workflow, or raise `mod_version` yourself.
- Local builds (`./gradlew build`) are `penguteams-2.0.0-dev.jar`. The server log shows the version and the git commit
  the jar was built from: `Pengu's Teams 2.0.0-beta.3 starting (build 39eed07d16)`.

`python3 tools/release/version.py plan` shows what the next release of each channel would be called.

## Publishing

1. Push to `main`. The push builds the jar and runs the checks; the run's summary lists the version each channel
   would publish.
2. Open **Actions -> Release -> Run workflow** (branch `main`), pick the channel (`alpha`, `beta` or `release`) and,
   if you want, a version bump. Press **Run workflow**. Picking the channel is the decision: there is nothing to
   approve. Don't want to publish? Don't start the run.
3. The run builds again with the final version, writes the release notes, tags the commit `v<version>`, creates the
   GitHub release `Pengu's Teams <version>` with the jar and uploads the jar to CurseForge (and Modrinth).
   A full release first moves `CHANGELOG.md`'s `[Unreleased]` section into the new version and commits it to `main`
   (`chore(release): v2.0.1 [skip ci]`). Alpha and beta leave `CHANGELOG.md` alone and use `[Unreleased]` as notes.

If the CurseForge upload fails (e.g. CurseForge was down), use **Re-run failed jobs** on the run.

## Writing the changelog

Add what changed under `## [Unreleased]` in [`CHANGELOG.md`](../CHANGELOG.md) as you go. If it is empty, the notes are
made from the commit messages since the last release.

## One-time setup on GitHub

All of it is in the repository's **Settings**.

1. **CurseForge token.** Create a token at **https://authors.curseforge.com/#/api-tokens**, then **Settings -> Secrets
   and variables -> Actions -> Secrets -> New repository secret**: name `CURSEFORGE_TOKEN`, value: the token.
   The CurseForge project is **1754549** (https://www.curseforge.com/minecraft/mc-mods/pengus-teams); to use another
   one, add the variable `CURSEFORGE_ID`. Without the token the GitHub release is still made and the upload job only
   prints a warning.
2. **Modrinth (optional).** Variable `MODRINTH_ID` (project ID or slug) and secret `MODRINTH_TOKEN`
   (https://modrinth.com/settings/pats, scopes "Create versions" and "Write projects").
3. **Pushing from the workflow.** If `main` has a branch protection rule that blocks direct pushes, allow GitHub
   Actions to bypass it (a full release pushes the changelog commit), and allow tags `v*` to be created.

## The scripts

| Script | Does |
|:--|:--|
| [`tools/release/version.py`](../tools/release/version.py) | `get` / `set` / `bump` mod_version; `plan` and `next <channel>`: the next version from the git tags |
| [`tools/release/changelog.py`](../tools/release/changelog.py) | finishes `CHANGELOG.md` for a full release and writes the release notes for every channel |
