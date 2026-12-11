# Original TabMenu native helper

`NativeTabs` consumes the original TabMenu declarations, icons and default-theme images. API: `isTabRoot`, `isTabPage`, `enter`, `switchTab`, `backToParent`, and `draw`. The Activity enters the selected tab automatically; immediate tab pages own Left/Right and Back. Nested menus keep normal navigation. Original occurrence paths and per-tab focus survive recreation.

The original layout specifies height68, selected/unselected heights39/33, width48 and overlap11. Existing original General/Display/Connectivity frames establish fifteen icon placements; all994 selected opaque pixels agree within8 channel levels. Exact measurements and original paths/hashes are in `evidence.json`; `inspect_tabs.py` reproduces them with the installed Pillow/NumPy runtime.

Root ran `Test-NativeTabs.ps1`: **88 host checks PASS**, plus Java8/API35 compilation. Host doubles test coordinates/navigation, not Android bitmap or font rasterization. The initial selected-icon assertion inherited a previously selected Calls tab; the corrected setup explicitly selects General before comparing General's icon. No production change was needed.

Integrated API26 device tests exercise all five Settings tabs and render all original inline declarations. Default-theme tab images and original icons are reused; two-row list semantics, all dynamic visibility, exact text raster and transition effects remain incomplete. The current body renderer uses the observed first-row origin97, row height31, original24R font and original highlight art. Original picture matching is not a complete-screen fidelity claim.

The worker provided the helper, measurements and host tests. Root took ownership after integration, canceled further worker edits, completed this report, corrected the test setup and routed future host outputs into the project artifacts directory. Generated compile directories and diagnostic PNGs are not part of the source-release export.
