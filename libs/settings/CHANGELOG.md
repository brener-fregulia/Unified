# Changelog: Unified Settings (Library)

Changes to `unified_settings`, the library nested into every Unified mod. The
format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Tags
use `settings/v<version>` ([versioning](../../docs/development/versioning.md)).
Nothing has been released yet.

## [Unreleased]

### Added

- 1.0.0: provider contract `unified.settings.api` (contract 1.0), discovery
  through the `unified-settings` entrypoint with deterministic order and
  failure isolation, the **Open Unified Settings** key (default `U`, category
  "Unified"), one **Unified Settings…** button in the Options screen, and a
  temporary entry screen listing the installed modules.
- 1.1.0: contract 1.1 adds `UnifiedSettingsProvider.workspace()` and
  `SettingsWorkspace` (defaults keep 1.0 providers working). The shared
  workspace (search, module/category/feature sidebar, drawer, footer with
  Retry/Undo) replaces the temporary entry screen; `U` also works on the
  title screen.
- 1.3.0: contract 1.2. **Enable experimental features** on Home (default
  No), stored as `experimental_features_enabled` in
  `config/unified_settings/config.json`; `ExperimentalFeatures` API
  (`enabled`, `setEnabled`, `addListener`) for modules to gate their own
  experimental features at run time; `SettingsWorkspace.experimental` marks
  such features "(Experimental)" in the sidebar. Additions with defaults
  only; mods built with it require `>=1.3.0`.
- 1.2.0: a shared `FeatureSwitch` (ON/OFF) widget for module panels, drawn
  like the approved QoL switch. Contract unchanged (1.1).
- **Home** in the shared workspace: a permanent Home row at the top of the
  sidebar and a Home page with the installed modules (name, description,
  Open) and the workspace preferences. The workspace now opens on Home
  instead of the first feature (QoL's Food HUD).
- **Opening behavior** preference (`opening_behavior`: `home`, the default,
  or `last_feature`), stored by the library in
  `config/unified_settings/config.json` with the last selected module and
  feature ids. A remembered feature that is no longer available opens Home.
  Contract unchanged (1.1).

### Fixed

- The Home row stays visible: it is fixed above the scrolling sidebar, so
  restoring or selecting a feature near the end of a long sidebar no longer
  scrolls it out of view.
