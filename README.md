# QuestBoard

Standalone Hytale mod that adds a clickable Quest shell UI with two entrypoints:

- Tab anchor button (`MapServerContent` by default)
- `/quest` command fallback

## Branching Model

- Default branch: `dev`
- Integration flow: feature branches -> `dev`
- Release flow: `dev` -> `main`
- Release gate: PRs targeting `main` must originate from `dev`

## Commands

- `/quest` or `/quest open`: open quest shell page
- `/quest anchor status`: show active anchor id
- `/quest anchor list`: show candidate anchors for discovery spike
- `/quest anchor use <anchorId>`: switch active anchor and resend button to online players
- `/quest anchor send [anchorId]`: send debug-labeled quest button to your selected anchor
- `/quest anchor clear [anchorId]`: clear quest button from a selected anchor

## Build And Install

- Sanity checks (no Hytale required): `./gradlew ciCheck test`
- Full local packaging + copy to Mods: `./gradlew clean build`
- Direct packaging task: `./gradlew hytaleJar`
- Explicit install + validation: `./gradlew installToHytaleMods verifyInstalledModJar`

Artifacts:

- `build/libs/quest-board-<version>-core.jar`
- `build/libs/quest-board-<version>-hytale.jar`

`installToHytaleMods` copies only the `-hytale.jar` artifact to your local `Hytale/UserData/Mods` directory and removes any legacy non-hytale `quest-board-*.jar` files.

## Release Automation

- `ciCheck` workflow validates repo/build checks on PRs and branch pushes.
- `Repo Boundaries` workflow enforces shared-scripts boundaries and `main` release-path gating.
- `PR Title Check` enforces semantic PR titles.
- `Release` workflow (Release Please) manages stable releases from `main`.
- `Dev Prerelease` workflow publishes `vX.Y.Z-dev.<run_number>` prerelease tags from `dev`.

Version source of truth: `version=` in `gradle.properties`.

## Repo Contract Scripts

- `./scripts/verify-repo-contract.sh`
- `./scripts/check-dev-main-sync.sh`

These verify repository invariants (remote, default branch, workflow contracts, and `dev`/`main` promotion hygiene).
