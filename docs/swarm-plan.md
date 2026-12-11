# Native launcher task graph

Current scope: full native Sony application shell. Primary Android counterparts
do not satisfy calls/SMS/media/tools/settings. The preview table below describes
the previous resource milestone, not complete application acceptance.

| Current work | Dependencies / ownership | Status and acceptance |
| --- | --- | --- |
| Native apps and manifest | prior module workers; root integration | saved API26 surface runner1589 checks, separate virtual-modem call/inbound-SMS and Shizuku brightness evidence |
| Qin Menu/Back and held Send protection | root shared Activity/editor | short Menu=LSK/Back=RSK; held Back fires before release at650ms; recovery28 checks pass; physical handset remains open |
| Shizuku OEM startup compatibility | root | separate-service timeout falls back to direct settings Binder;17 direct checks +28 recovery pass; F22 execution unverified; radio/manual clock/APN excluded in compatibility mode |
| SMS status regression | root receiver/test | result captured before goAsync; native virtual-modem Sent observed; callback/provider9 checks pass including cleanup |
| Code memo | implementation/test workers settled; root integration | host911+57 and real AndroidKeyStore/device70 checks pass; host full recreation remains open |
| RSS | worker package/tests/doc settled; root host/browser | host62; actual refresh/articles/read-state/cold cache/failure retention/Delete No/Yes pass; browser missing-provider fallback fixed/tested |
| Census/validation/memory | root | generation/check pass309 declarations/406historical records;49 native functional leaf subsets; complete app parity remains open |

v0.3.1 source is published; v0.3.2 adds direct settings compatibility. MMS/email, original profiles/settings,
MusicDJ/VideoDJ/original Java apps/games and other app commands remain in the
coverage work queue. Root owns shared build/manifest, device tests and publication.

Acceptance follows `../fidelity/README.md`: actual native Android UI using original Sony resources/formats/recovered behavior, physical keys, Android handoffs and installed apps. Original firmware execution and the old invented-art/widget prototype are rejected.

| Work | Owner/output | Result |
| --- | --- | --- |
| Original assets, symbol/language/icon formats | resource/linker/theme workers | complete, independently verified |
| Original menu/layout/SWF/mono models | format workers | source-preserving native models; runtime limits documented |
| Main-menu geometry/key contract | desktop worker | recovered enum13 WFX positions and all48 arrows |
| Original theme/GIF and status | artwork/chrome workers; root integration | all51GIFframes exact; native battery/signal/original fonts |
| Native menu stack and Android boundary | navigation/bridge workers |38inline menus,12-cell main,57service mappings, apps |
| Native Canvas/Activity/keys/tabs | root plus tab helper worker | integrated; original resources and Android adapters |
| Cold launch | root | asynchronous cached resources; proven chrome slots avoid eager whole-language expansion |
| Device/resource/SAF regression | test workers plus root |1,209native,408resource and56SAF checks; final release notes record latest runs |
| Public distribution | root | local build/signature and public GitHub Releases; no Actions |

All original-source changes remain separate from Android implementation. Full1:1 completion remains open: text raster, translucent compositing, transitions/GIFtiming, original internal actions/editors and dynamic visibility need further recovery and comparisons. A native-resource preview must not be described as fully faithful.
