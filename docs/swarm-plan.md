# Android launcher task graph

Acceptance: installable native Android HOME launcher, K770-inspired standby and twelve-icon menu, complete D-pad/centre/back/softkey navigation, installed-app launching, Android phone-service redirects, usable scoped file management and local utilities. No software numeric keypad or phone bezel. Android 8+ baseline; physical Qin device validation remains separate from emulator validation.

| ID | Dependencies | Owner / files | Validation | Status |
| --- | --- | --- | --- | --- |
| A | none | root: Gradle, manifest, LauncherActivity, NavigationModel, CalculatorEngine, scripts | APK build and 2,869 host checks pass | implemented |
| B | API contract A | service worker: PhoneBridge, AppCatalog, DeviceStatus | integrated build/lint pass; runtime intents unverified | complete |
| C | API contract A | utility worker: ToolsActivity, FilesActivity, utilities docs | integrated build/lint; root calculator checks pass; providers unverified | complete |
| D | API contract A | visual worker: RetroTheme, launcher_icon, design docs | retry completed; source/resource compilation pass; visible layout unverified | complete |
| R | A B D | independent read-only review | three findings addressed by root; device regression cases compiled | complete |
| E | A B C D R | root: integration, regression verification, README, memory, private release | assemble/lint/signature pass; Android package service boot blocked runtime | preview packaged; handset/runtime qualification remains |

Workers shared the checkout with disjoint ownership and all are settled. The original visual worker failed with a provider 403; the user requested and received a successful restart. Root owns integration and memory. The user subsequently authorized a private GitHub repository and local-build Release uploads, explicitly rejecting GitHub Actions. Only Android source is exported; existing firmware/evidence remains untouched. See validation.md for exact limits.
