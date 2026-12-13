# KEYFLOW_UI_SPEC — Keyflow v1.7.0 visual UI map

Evidence sources (static, REA + on-device, no guessing):
- REA `inspect_android_package` on `base.apk` (evidence `ev_74924a2e…`, bundle `pkg-base.json`): manifest, components, permissions.
- Decoded resources: `res/values/colors.xml`, `res/values/themes.xml` (apktool decode of base.apk).
- Decompiled sources: `com.angkin.keyflow.MainActivity`, `com.angkin.keyflow.nativeverify.NativeIdentity`, `defpackage/XuN3CnSN.java` (English strings, 1,360 fields), `defpackage/{LBc4srNz,s6ywdNNGm,PEq6RW8,FOLpGrtA,iKjF9NS,NuJAJB,reWT2Wwam}.java` (other 7 locales).
- On-device captures (Infinix X6831, 1080×2460 @ 480dpi ⇒ **dp = px ÷ 3**, 360×820dp, 90 Hz): workbench, profile, settings, new-project dialog, editor (empty/selected), text/style/layout/animator panels, solid color picker, move/attributes, quality/grid/layers/more/parent menus, media picker, export, animator-create sheet, 3D popover.
- Play Store listing screenshots 1–5 (Pro Effects, Graph Editor, Motion Blur timeline, Vector Graphics, Masking Layer).

This document is **visual UI + interaction only**. All sizes below are dp unless marked px (device capture bounds ÷ 3).

---

## Pass 1 — Every screen & navigation route

**Navigation model:** single-activity Compose. `AndroidManifest.xml` (REA `inspect_android_package`) declares exactly one app activity:
`com.angkin.keyflow.MainActivity` (exported, `LAUNCHER`, `singleTask`, portrait). Library activities only otherwise: `AdActivity`, `OutOfContextTestingActivity`, `NotificationHandlerActivity`, `HsdpShimActivity`, `ProxyBillingActivity(V2)`, `GoogleApiActivity`, `PlayCoreDialogWrapperActivity`, `com.pairip.licensecheck.LicenseActivity`.
Code searches in `MainActivity.java` (`setContent` ×3 at onCreate, `Scaffold` ×0, `NavHost` ×0, `Dialog(` ×0, `BottomSheet` ×0) and across sources (`NavHost`/`BottomSheetDialog` only in `com.angkin.keyflow.R` library style IDs) prove: **no NavHost, no Fragments** — screens are Compose state branches inside `MainActivity.onCreate → setContent` (`MainActivity.java:388-732`), panels are in-place swaps, menus are anchored popovers.

### Screens (app-owned)
| # | Screen | Entry | Citation |
|---|---|---|---|
| 1 | Workbench (home) | launcher | device capture; `XuN3CnSN.ywkS2="Your workbench"` (line 178) |
| 2 | New Project dialog | `+ NEW PROJECT` | device capture; strings `New Project/Project Name/Canvas/Quality & FPS/Aspect Ratio/Custom` |
| 3 | Editor (empty) | create/open project | device capture; `MainActivity.onCreate` |
| 4 | Editor (layer selected) | tap track/canvas layer | device capture (Text/Solid selected states) |
| 5 | Text panel — tabs Text / Style / Layout / Animator | Edit Text action | device captures `tt_panel/tt_style/tt_layout/tt_anim2`; `XuN3CnSN` Text/Style/Layout/Animator field groups |
| 6 | Add Animator sheet | Animator tab → `+ Add Animator` | device capture; strings `Flow/Range/Presets` (`XuN3CnSN`) |
| 7 | Solid Color panel (Adjust / Color tabs, colour picker) | add Solid | device capture `ed_solid`; strings `Saved Palette/Pick from preview` |
| 8 | Move panel (Attributes / Anchor & Align) | Move action | device capture `ed_more_rail`; strings `Position/Scale (%)/Rotation/Opacity (%)/Anchor & Align` |
| 9 | Mask panel (Masks/Draw/Feather/Roto tabs) | Mask action | Play screenshot 5; strings `Mask 1/Rectangle/Ellipse/Pen/Mode Add/Inverted` |
| 10 | Puppet panel | Puppet action | strings `Puppet/Pin/Mesh/Auto-key/Sway…`; Play listing “new Puppet pins” |
| 11 | Parameters panel | Parameters action | strings `Parameters are sliders…/Quick face rig/Auto blink/Lip sync` |
| 12 | Effects library | layer panel (Add Effect) | Play screenshot 1; strings `Search effects/Recently used/Popular/Distort/Simulation/Generate/Motion/Stylize/Keying/Transition/Controls/Repeater/One-tap recipes` |
| 13 | Graph editor | rail graph icon / Ease tab | Play screenshot 2; strings `Ease/Value/Speed/Bezier/Elastic/Bounce/Wave/Steps` |
| 14 | Media picker “Add Media” (Photos/Videos/Audio) | Media add button | device capture; strings `One after another/All at once/Choose from device/Browse all folders` |
| 15 | 3D add popover (Import model / 3D Text / Light / 3D Scene) | 3D add button | device capture `tt_a` |
| 16 | Export Project | Export pill (editor top bar) | device capture `ed_export`; strings `Video Output Format/Resolution/Frame Rate (FPS)/Bitrate/Estimated File Size/Estimated Export Time` |
| 17 | Profile | FREE pill (workbench) | device capture `profile`; strings `Free plan/Subscription/What Pro unlocks` |
| 18 | Pro paywall (Upgrade to Pro) | Profile → Upgrade / export gate | strings `Weekly/Monthly/Yearly/Best value/Subscribe/Welcome to Keyflow Pro!` (not tapped on-device) |
| 19 | Settings | gear (workbench) | device captures `settings1-3`; strings section headers |
| 20 | Language picker | Settings → Language card | strings `Use phone language` + locale classes (Pass 2) |
| 21 | Plugins | Settings → Plugins row | strings `No plugins yet/Install from file/.kfplug`; manifest `ComponentDiscoveryService` Firebase registrars are library-side |
| 22 | Project Settings | editor gear (unselected state) | strings `Project Settings/Resolution/Frame Rate (FPS)/Aspect/Custom/Canvas/Quality & FPS` (not captured on-device) |
| 23 | 3D View | editor top-bar 3D icon | strings `3D View/Active Camera/Custom View/Top/Left` (not captured) |
| 24 | Expression editor | Attributes rail More → Expression… | strings `Code editor/Convert to expression/Show code` |
| 25 | Link & Behaviours editor | Attributes rail More → Link & Behaviours… | strings `Link/Noise/Oscillate/Loop keyframes/Steps/Add a card…` |
| 26 | Crash report dialog | uncaught exception | strings `The app closed unexpectedly/Send report/Not now`; `MainActivity.onCreate` sets handler writing `files/crash.log` (MainActivity.java:403-420) |
| 27 | Problem report | Settings → Help → Report a problem | strings `Report a problem/One-line summary/What went wrong/Attached automatically` |

### Modals & menus (anchored popovers, all observed)
- Quality dropdown (Full/Half/Third/Quarter/Auto) — under transport `Full` pill.
- Grid & guides popover — under transport grid icon (zoom row, Pinch toggle, Grid+Cells, Color, Thickness, Rule of thirds, Safe areas).
- Layers menu — under transport layers icon (Clipboard status; Copy/Paste/Properties/Duplicate/Preset icon row; Select All Layers; Select Multiple Layers; Group Layers; Show All Keyframes; Hide All Keyframes below fold).
- Top-right More menu (selected layer) — Label color swatches, Fill Canvas, Fit to Canvas, Flip Horizontal, Flip Vertical, Convert to Path.
- Parent picker — None + every layer name.
- Attributes rail More menu — property header (e.g. “Position”), Separate dimensions, Move mode, Reset to default, Expression…, Link & Behaviours….
- Marker dialog — transport bookmark (strings `Name marker/Marker name`).
- 3D add popover — Import model / 3D Text / Light / 3D Scene.
- Ad/Pro export gate dialog — strings `Unlock Pro to export/Watch an ad to export/No more ad exports today…`.

### Bottom bars (scrollable, both fully enumerated on-device)
- **Add bar (nothing selected):** Media · 3D · Text · Solid · Adjustment · Null · Shape · Vector · Camera (PRO badge on Camera).
- **Selected-layer action bar:** Text layers: Edit Text · Animate · Move · Mask · Puppet · (scrolls) Parameters…; generic layers: Edit · Move · Mask · Puppet · Parameters…; leftmost green back-chevron returns to add bar.
- **Trim pill (selected, panel closed):** 4 segments — trim-start, trim-end, split (green glyphs), delete (red trash).

---

## Pass 2 — Colours, typography, assets

### Colours (exact, `res/values/colors.xml` + `themes.xml`)
| Token | Hex | Source |
|---|---|---|
| `keyflow_background` | `#FF020202` | colors.xml:62; status+navigation bar colour in `Theme.Keyflow` (themes/styles.xml:1519-1530) |
| `keyflow_accent` | `#FF1DB954` | colors.xml:60; `colorPrimary/colorSecondary` |
| `keyflow_accent_dark` | `#FF17A048` | colors.xml:61; `colorPrimaryVariant/colorSecondaryVariant` (bevel button underside) |
| onPrimary / onSecondary | `#FF000000` | Theme.Keyflow items |
| windowLightStatusBar / windowLightNavigationBar | `false` | Theme.Keyflow |
| Preview canvas (sampled) | `#1A1A1C`–`#1F1F21` | screenshot pixel probes (shot2/shot4) |
| Inspector panel (sampled) | `#0C0C0C`–`#101010` | screenshot probes |
| Cards (sampled) | `#141416`–`#1C1C1E` | profile/settings captures |
| Chip grey (sampled) | `#26262A`–`#2A2A2E` | mask/weight pills, shot5 |
| Text track blue (sampled) | `#2196F3`-family | timeline text track + Media picker selected pill |
| Label-color palette (device) | blue(selected, white ring) · red · orange · olive-gold · green · slate-teal · blue · purple · pink · grey | More-menu capture; strings `Label color 1..9/Automatic` |
| Encoder warning amber (sampled) | `#FFB300`-family | Export capture ⓘ note |

No other app colours exist in `colors.xml` (98 entries, remainder are library `abc_/mtrl_/material_` tokens).

### Typography (from captures; no custom font resources ship — system sans, weights via Compose FontWeight)
- Workbench wordmark: “KEYFLOW” green, bold, letterspaced (~3dp tracking), ~14sp.
- “Your workbench”: white, bold, ~54sp/58sp line height.
- Screen titles (Profile/Settings/Export, centred): accent green, bold, ~21–22sp. Editor title (project/layer name): white/grey bold ~19sp; timecode under it grey ~12sp (`00:00:00 / 00:05:00`).
- Section headers: white semibold ~16sp. Body: white ~14–16sp. Secondary/helper: `#9E9E9E` ~13–14sp, faint `#757575` ~11–12sp.
- Tab labels: ~13–14sp; active = accent green + 2dp underline; inactive = grey.
- Timeline track label: white bold ~11sp inside clip; ruler numbers grey ~9–10sp; playhead bubble black bold ~10sp on green pill.
- Buttons: bold ~15–17sp; primary green buttons use black text.

### Shapes & sizing tokens (from captures, dp)
- Home bevel buttons: height ~58dp, radius 24dp, 3–4dp darker underside offset.
- Cards: radius 20dp (profile/settings), 16dp (project cards, fields), 12dp (tiles, chips row items), 8dp (small chips), 50% (pills/circles).
- Transport icons: ~40dp touch targets, glyphs ~22sp; play button = 46dp circle outline 2dp.
- Timeline tracks: ~26dp high, radius 4dp, eye gutter ~28dp wide.

### Assets / icons
- **No app-specific drawable files ship in the APK.** REA inventory of `base.apk` (437 entries) + drawable listing: only library drawables (`abc_*`, `mtrl_*`, `admob_*`, password visibility). Every toolbar glyph (grid, bookmark, layers, undo/redo, cube, gear, play) is a Compose Material vector drawn in code — reproduced here as glyphs.
- Launcher icon: `res/mipmap-xxxhdpi/ic_launcher.webp` (+ densities) — green Android-on-grid artwork.
- Bundled visual assets: `assets/thumbnails/{sample.jpg, sample_night_market.png, sample_key.jpg, sample_color.jpg, subject_sneaker.png, sample_night_market_depth.png}` (in-editor sample media, REA inventory).

---

## Pass 3 — Layout hierarchy per screen (top → bottom)

### 3.1 Workbench (home)
`Column(bg #020202, faint green radial glow top-right)`
→ Row: `KEYFREE` (green, letterspaced) … FREE pill (1dp grey outline, person glyph + “FREE”) · gear circle (1dp outline)
→ `Your\nworkbench` (~54sp bold white)
→ 1dp divider `#26262A`
→ project list (empty state: “No projects yet”, grey) / project cards (dark, radius 16, thumbnail + name + meta + Open/Delete)
→ bottom fixed: `IMPORT PROJECT FILE` green bevel pill (folder glyph) · `+ NEW PROJECT` green bevel pill.

### 3.2 New Project dialog (bottom-sheet card, radius ~28dp, bg #111113)
Title `New Project` (green bold ~24sp) → `Project Name` label (grey) → outlined field (radius 16, `#17171A` fill, value “Project 1”)
→ segmented control `[Canvas | Quality & FPS]` (selected: `#2A2A2E` pill + green text)
→ **Canvas tab:** `Aspect Ratio` label → 4-col tile grid (16:9 selected by default: green-outlined rect icon + green label on `#232326`; others grey rect + grey label) 16:9 · 9:16 · 1:1 · 4:5 / 4:3 · 3:4 · 3:2 · 21:9 → Custom row (rect icon, “Custom”, two 64dp number boxes `16 : 10`)
→ **Quality & FPS tab:** resolution/FPS controls (see Export pills)
→ summary pill (outlined radius 16): `1920 × 1080` (white bold, left) · `1080p · 30 FPS` (grey, right)
→ actions: `Cancel` (`#2A2A2E` pill) · `Create Project` (green pill, black bold).

### 3.3 Editor — chrome (all states)
Top bar (h≈56dp, bg ≈#0C0C0C): back chevron ‹ · [title block] · state icons · Export.
- Unselected: title = project name (white bold) + timecode `HH:MM:SS / HH:MM:SS` (grey); right: 3D-view icon (circular arrows + “3D”), gear, `Export` green pill (radius 14, black bold).
- Selected: title = layer name (grey `#BDBDBD`); right: 3D-Layer cube icon (tint = on), Motion Blur switch (white ON), Parent icon, ⋮ More.
Preview canvas: letterboxed dark workspace (`#141416` sampled, faint grid in screenshots), content centred; **selection = green dashed bounds + white square corner handles + top-centre rotation handle (green stem + circled dot) + centre move dot**.
Transport bar: 1dp divider with 36dp white drag-pill at left → icon row (~48dp): grid ▦ · `Full` outlined pill (quality dropdown) · bookmark ⚑ · prev-frame ‹≡ · play (46dp white ring circle) · next-frame ≡› · layers ⧉ (menu) · undo ↩ (grey when empty) · redo ↪.
Time bubble: green pill `HH:MM:SS` centred on playhead at ruler top; 2dp green playhead line runs through ruler + all tracks.
Timeline: ruler (second numerals 1,2,3… + ticks, green top edge) → tracks (eye gutter ~28dp; clip = type-coloured rounded-4dp bar with white in-cap triangle at left, white bold name inside-left, grip ≡ at right, vertical striping, keyframe diamonds on selected track).
Add bar (unselected, scrollable): Media · 3D · Text · Solid · Adjustment · Null · Shape · Vector · Camera(+PRO badge) — outline icon ~26dp over 11sp label.
Trim pill (selected, panel closed): floating radius-28 pill, 3 green trim/split segments + red trash; below it the contextual action bar (scrollable, icon+label).

### 3.4 Text panel (selected text layer)
Left rail (46dp): ✕ close · ◆ keyframe · ⌁ graph · ⋮ more.
Tabs: **Text** · Style · Layout · Animator (green underline on active).
- *Text tab:* text field card (`#2A2A2A`, radius 16, pencil icon) → Font card (Aa tile, “Font” grey over “Default” white, right “System ›”) → weight pills row (Italic icon tile, Light, **Regular = green/black**, Medium, SemiBold — horizontally scrollable) → Case row (label + segmented `As typed`(green) / AB / ab / Ab) → Size row (custom green slider + outlined value box `48`).
- *Style tab:* preset tiles row (`+ Save` green-outlined, Clean (white Aa), Outline (yellow Aa), Caption (black-on-yellow Aa), Elegant…) → Fill row (label + colour dots, selected = white ring; ⋯ more) → Stroke row (grey button w/ pencil + dots, last disabled) → Background row (button + dots, olive selected ring) → Gradient row + switch.
- *Layout tab:* Align segmented icon buttons (centre = green) → Paragraph box (label + grey helper “Wrap lines at the box edge” + switch) → Spacing (custom slider + value box `0`) → Line (slider + `1.2`) → Path Options header.
- *Animator tab:* empty state (“No animators yet.” centred grey + full-width green bevel `+ Add Animator`) → Add Animator sheet: two preview cards (static “Text” / selector-bars “Te”) with `Flow` (“Entrance in one go: Strength, Delay, FROM values”) and `Range` (“Properties driven by Range and Wiggly selectors”), then `✦ Presets ›` row.

### 3.5 Solid panel
Tabs Adjust · **Color** (green). Colour picker: SV gradient square (radius 12) + hue strip + alpha checker strip (white ring thumbs) → swatch box + hex field `#1A1A2E` + `100%` + eyedropper (green) → Saved Palette (`+` circle; long-press deletes a swatch per strings). Solid layer fills canvas; its track takes the layer colour (dark striped).

### 3.6 Move / Attributes panel
Tabs **Attributes** · Anchor & Align. Rows are ruler-scrub sliders: dark card (radius 12), label left (active property green), tick ruler with numerals (−970/−960/−950 · 80…120 · 340°…20°), green thumb stem, floating green value bubble (black bold), Position row adds two black value boxes (`-960 X` green text, `-540 Y` white). Rail ◆ active (green) = keyframes shown; rail ⋮ opens property menu (Separate dimensions / Move mode / Reset to default / Expression… / Link & Behaviours…).

### 3.7 Graph editor (Play screenshot 2)
Header tabs **Ease**(green) · Value · Speed, right context `Position → 1 → ∞3` (grey) → row: `Bezier ▾` pill + `cubic-bezier(0.72, 0, 0.16, 1.0)` grey text → graph area (outlined, grid): white curve, orange handle dot, green endpoint dots; right column = 4 curve-preset thumbnails (dark boxes). Left rail of panel: ✕ / ◆ / ⌁ / copy icons.

### 3.8 Mask panel (Play screenshot 5)
Tabs Masks · Draw · Feather · Roto. State: canvas ellipse mask with white/green handles (edge dots + “Point 4” tag). Controls: green `Mask 1` pill (selected), grey pills `+ Rectangle` `+ Ellipse` `+ Pen`, `Mode Add ▾`, `Inverted` + green switch ON, duplicate + red trash icon buttons.

### 3.9 Effects library (Play screenshot 1)
Sheet bg `#020202`: category header rows (white bold `Stylize · 6`, `Distort · 10` … right-aligned grey `See all`) → 3-column tile grid: square radius-12 preview thumb (image fill or dark grey with subject cut-out) + white 11sp label below (`Brightness/Contrast`, `Hue/Saturation`, `Fill`, `Vignette`, `Curves`, `Levels`, `Glow`, `Drop Shadow`, `Border`, `Find Edges`, `Pixelate/LED`, `Halftone`…).

### 3.10 Media picker
Full screen: ✕ + `Add Media` (white bold, left) → segment pills Photos(**blue**, white text) / Videos / Audio (grey) → `When adding several files` (grey) → two cards: `One after another` (selected: blue 2dp border + blue mini-timeline icon) / `All at once` → helper text → centred explanation paragraph → `Choose from device` (blue pill) → `Browse all folders` (dark pill) → footer `PSD files: tap Browse all folders`.

### 3.11 Export Project
Centred green title + project name (grey) under, back chevron left. `Video Output Format` (white bold) → `Resolution` label → 3 pills 720p / **1080p(green)** / 4K (h≈56dp, radius 14) → amber ⓘ encoder-max note → `Frame Rate (FPS)` pills 24/30/**60**-style segmented → `Bitrate` 3×2 pill grid (Auto selected+green / Low / Medium / High / Max / Custom) → grey note “The encoder will use 9.9 Mbps.” → estimate card (label grey, `~6.17 MB` white bold ~26sp, green ↓ icon in grey rounded square at right) → bottom row: `Cancel` outlined pill · `Export Project` green bevel pill.

### 3.12 Profile
Green centred title. Card (radius 20, `#141416`): avatar circle (person glyph, grey ring) · `Free plan` (white bold) + outlined `FREE` badge · grey description. `Subscription` header → card rows (Status … Not subscribed; Checked with Google Play … timestamp right-aligned). Full-width green bevel `Upgrade to Pro` · centred grey `Refresh status`. `What Pro unlocks` + right grey `Needs Pro to export` → card list with lock glyphs: 3D Camera layers · Speed ramps · Video stabilizer · Warp lattice on layers and groups · 62 Pro effects.

### 3.13 Settings
Green centred title. Section header (white semibold) + dark card (radius 20) pattern:
- Keyflow Pro card (title + grey subtitle “Unlock all Pro effects, Camera and speed ramps”)
- Language card (globe icon, `English` white, `Use phone language` grey, chevron ›)
- Interface size card (text rows; selected = **green text**; helpers under Automatic/Follow Android; footer row `Size in use (vs. Android)` … `100%`)
- Plugins card (“No plugins installed”)
- App card (`Keyflow` … `1.7.0 (build 41)`; `Built` … `2026-11-26`)
- This device card (Model / Android / GPU rows label-left value-right; `Copy device info`)
- Help section (Report a problem; Join the Keyflow Discord + grey subtitle)
(Keyfree keeps its mandated topmost Check-for-Updates card above these, styled identically.)

### 3.14 Menus (all dark `#1C1C1E` cards, radius ~16–20dp)
- Quality: Full(green)/Half/Third/Quarter/Auto rows.
- Grid & guides: zoom row (`− 100% +` chips + green `Fit`), `Pinch to zoom` + helper + switch, `Grid` + switch, `Cells` (− 8 +), `Color` (white swatch + chevron), `Thickness` (vertical green slider + `Hairline`), `Rule of thirds` + switch, `Safe areas`…
- Layers: `Clipboard empty` grey status; icon row Copy / Paste(greyed when empty) / Properties(greyed) / Duplicate / Preset; list rows with glyphs: Select All Layers · Select Multiple Layers · Group Layers · Show All Keyframes…
- More (layer): `Label color` + 10 swatches (Automatic “A” blue selected w/ white ring) → Fill Canvas · Fit to Canvas · Flip Horizontal · Flip Vertical · Convert to Path (glyph + white label rows).
- Parent: `None` + layer names.

---

## Pass 4 — Animations, custom drawing & gestures

**Code evidence (named-API search over decompiled sources):** `AnimatedVisibility` — `defpackage/X5PRUel.java` (6 uses, the renamed Compose animation file also imported as `androidx.compose.foundation.layout.X5PRUel`); `ValueAnimator` — Material `BottomSheetBehavior.java` (sheet slide physics for panels/dialogs); `Canvas` custom drawing concentrated in `defpackage/HlFwR.java` (322 hits, Compose Canvas painter core) plus UI files; `onDraw` in `ve.java`/`st.java`/`qs.java`. **Absent:** Lottie (0), MotionLayout (0), Crossfade (0), named `tween()/spring()` (0 — R8 renamed the animation specs, so numeric durations are not directly readable; see observed behaviour below). Effects themselves are GLSL shader strings in `defpackage/G5BExk.java` (4.5 MB shader-source file, e.g. `Color(vec3…)` GLSL) rendered through the GLES3 pipeline.

**Observed motion (on-device):**
- Panels/dialogs/menus: bottom-sheet style slide/fade (Material BottomSheetBehavior), anchored popovers scale/fade from their anchor pill.
- Playhead: 1:1 drag scrubbing with green time bubble following; ruler ticks snap per second.
- Ruler-scrub sliders (Attributes): drag horizontally anywhere on the row — ticks + green value bubble track the finger, value commits on release (keyframe ◆ in rail toggles keyframe visibility; values are px/deg/% in canvas units).
- Canvas gestures: drag layer to move (centre dot), corner handles to scale, top handle to rotate; pinch to zoom preview, two-finger pan, double-tap resets (transport grid desc: “Grid & guides. Resize preview (double tap to reset)”); hold interactions labelled in-UI (“Tap Select” / “Hold Move point”, vector panel); long-press to preview media in picker and to delete saved-palette swatches (strings).
- Transport: hold frame-step repeats while pressed; playhead bubble `HH:MM:SS` updates live.
- Graph editor: curve handles are draggable dots (orange = control handle, green = endpoints); preset thumbnails apply named easings (Bezier shown with its cubic-bezier parameter text).
- Text animators: per-character/word/line ingress driven by Range/Wiggly or Flow (Strength/Delay/FROM) — animated preview cards in the Add Animator sheet show selector bars over glyphs.

**Custom drawing inventory:** dashed green selection bounds with handles; ruler tick strips in Attributes sliders; easing curve canvas with grid; timeline waveform (green peaks inside video track) + filmstrip thumbnails; vector path stroke with point handles/tags (“Point 2”); ellipse mask with edge handles (“Point 4”); procedural effect previews (29+ GLSL effects); grid/safe-area overlays.

---

### Implementation mapping (Keyfree)
Keyfree implements this spec in `Theme.kt` (`KfColors`), `MainActivity.kt` (workbench, dialogs, profile/settings, export, updates, advanced importer), `Editor.kt` (editor chrome, timeline, panels), `Effects.kt` (preview-quality scaling), `Render.kt` (PNG frame render), `VideoExport.kt` (MP4 H.264/AAC encode + gallery save), `ProjectExportScreen.kt` (export flow with preview), `EditorExtras.kt` (Text Animation sheet, Expression editor, Link & Behaviours, Detect Dead Frames, 3D View), and `MoreScreens.kt` (Pro, Language, Report a problem, crash report). Editor chrome icons are Keyfree's own canvas line-icon set (`Icons.kt`, fixed 24dp box per glyph) used across the top bar, transport bar, timeline eye column, add bar, trim pill, action bar and inspector rail; the timeline aligns every track to a fixed 44dp eye column with the ruler/playhead bubble offset from the same anchor, and scrubbing is done by dragging the ruler. Deviations are intentional only where the original is paywalled/protected: Pro items render as unlocked (green checks instead of locks), the Pro screen documents the original subscription while Keyfree ships everything free, and the media/export accents follow the captured blue/green usage. Remaining equivalents rather than pixel-identical surfaces: GPU 3D model viewport (model layers store clip/transform/material/light state; rendering is a perspective-stage equivalent), true effect-preview shader renders, and link-behaviour cross-layer resolution (stored; evaluated where the pass supports it).
