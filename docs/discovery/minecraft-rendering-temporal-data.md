# Discovery: depth, motion vectors and temporal jitter in Minecraft 26.3

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Written 2026-12-02 for backlog item
[BL-G1](../development/technical-backlog.md#a7-future-graphics-research)
(research item [Approved 2026-12-01]). It answers the questions in
[graphics discovery §13](unified-graphics-rust-vulkan.md#13-pending-research-depth-motion-vectors-and-temporal-jitter)
for future Unified: Graphics work (milestones G5 and G6). **Research only**:
nothing here captures depth, writes motion vectors, jitters the camera or adds
FSR or Vulkan code. It is unrelated to the GUI themes.

Evidence labels: **Verified** (read in the Minecraft 26.3 merged client jar
with `javap -p -c` and its bundled shaders, or in the Fabric API
0.166.2+26.3 jars), **Inferred**, **Unverified**, as in the
[GUI themes discovery](unified-gui-themes.md).

## Contents

1. [Frame structure](#1-frame-structure)
2. [Depth](#2-depth)
3. [Motion vectors](#3-motion-vectors)
4. [Temporal jitter](#4-temporal-jitter)
5. [Access paths by capability](#5-access-paths-by-capability)
6. [OpenGL and Vulkan](#6-opengl-and-vulkan)
7. [Consequences for temporal upscaling and FSR](#7-consequences-for-temporal-upscaling-and-fsr)
8. [Proposed experiments](#8-proposed-experiments)
9. [Open questions](#9-open-questions)

## 1. Frame structure

Verified, `GameRenderer.render` and `renderLevel`:

1. Clear the main target: color and depth (**depth cleared to 0.0**).
2. Lightmap; then `renderLevel`:
   - Build the level projection: a copy of `CameraRenderState.projectionMatrix`,
     multiplied by `bobHurt` and `bobView` (view bobbing lives in the
     **projection** matrix), then the nausea and portal warp rotate and
     scale; upload with `RenderSystem.setProjectionMatrix`.
   - `LevelRenderer.render(…)` builds and executes a **frame graph**
     (`FrameGraphBuilder`) with targets `main`, `depth_bounds`,
     `depth_bounds_culled`, `transmittance`, `accumulate`, `cloud_depth`,
     `terrain_depth`, `always_on_top_depth`, `entity_outline`. Pass names
     include sky, solid terrain, solid features, "Water mask", translucent
     terrain and features, "OIT cull Depth Bounds", "OIT Composite",
     "Features, World Border, Weather", "Integrate always on top depth",
     "See through features".
   - `render3dHud`: the first-person hand with its own
     `hud3dProjectionMatrixBuffer`, then `integrate3DHudDepth`.
3. Entity outline blit; post effects (spectator shaders).
4. Clear the main depth again.
5. GUI (`GuiRenderer.render`), drawn with its own orthographic projection.

26.3 renders translucency with **order-independent transparency** (OIT
targets `transmittance`, `accumulate`; shaders `oit_*.glsl`).

## 2. Depth

| Question | Answer | Evidence |
| --- | --- | --- |
| Usable depth attachment? | Yes. The main target has `D32_FLOAT` depth created with `COPY_DST`, `COPY_SRC`, `TEXTURE_BINDING`, `RENDER_ATTACHMENT` | Verified (`MainTarget`, `RenderTarget.createBuffers`, usage `15`) |
| Convention | **Reversed Z**: `Projection.getMatrix` passes `zFar` as near and `zNear` as far to `setPerspective`; depth is cleared to 0; pipelines use `GREATER_THAN` (20 references) and never `LESS_THAN`. NDC range follows `DeviceInfo.isZZeroToOne()` | Verified |
| Can a mod sample it? | Yes, as a texture (`getDepthTextureView()`), or copy it with `copyTextureToTexture`. Post-chain inputs accept `use_depth_buffer` (`PostChainConfig.TargetInput.useDepthBuffer`). Vanilla itself samples depth (`blit_depth`, `oit_depth_sample.glsl`, `DepthBoundsSampler`) | Verified (API); not run |
| When? | From the end of the world passes until `GameRenderer.render` clears depth before the GUI. Fabric `LevelRenderEvents.END_MAIN` and the `AFTER_TRANSLUCENT_*` events run inside that window | Verified (order and event list); exact event position in the frame graph Inferred |
| Is the final depth complete? | Opaque terrain and features, yes. Translucent layers write to OIT targets; whether they write main depth is **Unverified**. The hand is integrated after the world (`integrate3DHudDepth`) | Partly Verified |
| OpenGL versus Vulkan | Same API and format on both. NDC depth range may differ (`isZZeroToOne`); readback orientation Unverified | §6 |

## 3. Motion vectors

| Question | Answer | Evidence |
| --- | --- | --- |
| Does vanilla produce per-pixel motion vectors? | **No.** No shader writes velocity or reads a previous matrix (`grep` for velocity, motion, previous, jitter over all 89 shader files) | Verified |
| Previous-frame transforms? | **No.** `CameraRenderState` holds the current `projectionMatrix`, `viewRotationMatrix`, position and rotation only. `Camera` keeps only `eyeHeightOld` and `oldFovModifier` for smoothing | Verified |
| Camera-relative rendering | Shaders get `CameraBlockPos` and `CameraOffset` (`globals.glsl`), `ModelViewMat`, `ModelOffset` (`dynamictransforms.glsl`) and `ChunkPosition` (`chunksection.glsl`); the projection is separate (`projection.glsl`) | Verified |
| Reconstruct camera motion from depth? | Yes for **static** geometry: store each frame the unjittered view-projection and the camera position, then reproject `depth` with the inverse current and the previous matrices. The translation delta must include the camera-origin change, because positions are camera-relative | Inferred (standard technique; all inputs available) |
| What else is needed for moving things? | Entities (interpolated with partial ticks; animated models), block entities, particles, the hand, water and lava animation, clouds, weather, item frames and maps: each needs its previous-frame transform in a velocity pass or an extra output in its shaders. OIT translucency has no single depth per pixel, so it needs a reactive or transparency mask instead of vectors | Inferred |
| Sodium | Replaces terrain rendering (and its Vulkan draw context); terrain velocity would have to be produced in Sodium's path too | Inferred ([graphics discovery §3](unified-graphics-rust-vulkan.md#3-ecosystem-state-for-263)) |

## 4. Temporal jitter

- **Where:** the level projection is assembled in `GameRenderer.renderLevel`
  just before `RenderSystem.setProjectionMatrix` (§1). A sub-pixel offset
  is a translation in clip space applied to that matrix (offset ×
  2 / render size on the x and y of the third column). No Fabric hook
  exists there: a Mixin on that call is needed.
- **Must stay unjittered:**
  - frustum culling: `Camera.createProjectionMatrixForCulling` builds its
    own matrix (Verified), so it is unaffected;
  - the GUI: its own orthographic `Projection` (Verified);
  - `GameRenderer.projectPointToScreen` and anything that maps world
    positions to screen positions for UI;
  - the matrices saved for motion-vector reprojection (store the
    unjittered matrix and the offset separately).
- **Decide per pass:** the hand (`hud3dProjectionMatrixBuffer`) should be
  jittered with the same offset if it is upscaled with the world; the entity
  outline and post effects must use matching matrices.
- **Previous-frame state:** keep the previous unjittered view-projection,
  camera position and jitter index; reset history on teleport, dimension
  change, resize, render-scale change, large FOV change and screen effects
  that warp the projection (nausea, portal).
- **Unknown:** whether Sodium or Iris read the projection from
  `RenderSystem` or rebuild it; which jitter they would honor
  (Unverified).

## 5. Access paths by capability

| Capability | 1. Produced by Minecraft | 2. Public Minecraft API | 3. Fabric API hook | 4. Mixin or pipeline change needed | 5. Unsupported or unknown |
| --- | --- | --- | --- | --- | --- |
| Depth | Yes: main `D32_FLOAT`, reversed Z | `RenderTarget.getDepthTexture[View]`, `copyTextureToTexture`, post chains with `use_depth_buffer` | `LevelRenderEvents` (`END_MAIN`, `AFTER_TRANSLUCENT_*`, …) give a point inside the world render | None to read it inside those events; a copy is needed to use it after the GUI depth clear | Translucent depth under OIT; behavior under Iris shader packs |
| Camera matrices (current) | Yes | `CameraRenderState.projectionMatrix`, `viewRotationMatrix`, `pos` via `LevelRenderContext.levelState()` | Same events | Bobbing and nausea are applied after extraction: read the final matrix at `setProjectionMatrix` | — |
| Previous matrices | **No** | — | — | Store them each frame (no Mixin needed if read in an event, but the bobbed projection needs a hook) | — |
| Motion vectors | **No** | — | — | Static: a reprojection pass. Dynamic: velocity output in entity, particle and terrain shaders, or extra passes; Sodium's terrain path too | Animated textures, OIT layers, shader packs |
| Jitter | **No** | — | — | Mixin before `setProjectionMatrix` in `renderLevel`; hand projection too | Sodium and Iris interaction |
| Render scale (for upscaling) | Main target sized to the window | `RenderTarget.resize` | — | Resize main target and upscale before the GUI; touches every pass | Many mods assume window size |

## 6. OpenGL and Vulkan

- One frontend API (`renderpearl`) drives both backends; shaders are GLSL
  compiled to SPIR-V (`shaderc`) and back to GLSL for OpenGL
  ([graphics discovery §2.1](unified-graphics-rust-vulkan.md#21-layers)).
  A depth copy, a reprojection post chain or a jittered matrix written
  against it runs on both by construction (Inferred).
- `DeviceInfo.isZZeroToOne()` exists because the NDC depth range can differ;
  reversed-Z precision is best with a [0, 1] range (Inferred).
- Texture origin and Y orientation in copies and readbacks: **Unverified**;
  the experiments must compare both backends.
- FSR SDK integration is Vulkan-only and native
  ([graphics discovery §7](unified-graphics-rust-vulkan.md#7-upscaling-and-frame-generation-feasibility)).

## 7. Consequences for temporal upscaling and FSR

| Input FSR-style upscalers need | 26.3 status |
| --- | --- |
| Depth | Available (reversed Z, `D32_FLOAT`), inside the world render window |
| Motion vectors | Not produced. Static terrain reconstructable from depth and stored matrices; dynamic objects need new shader outputs |
| Jitter | Not present; feasible by Mixin at one point; culling and GUI already separate |
| Reactive / transparency mask | Not produced; OIT makes translucency the hard case |
| Exposure, history reset | Not produced; reset rules in §4 |
| Render-scale target | Not present; every pass writes the window-sized main target |

**Assessment:** depth and jitter are reachable with small, well-placed hooks.
Motion vectors for everything that moves, plus translucency, are the large
cost, and they touch Sodium's terrain path. A first temporal experiment should
be **static-scene only** (camera motion by reprojection) to measure quality
before any per-object velocity work. FSR 3.1+/4 additionally needs native
Vulkan integration (Q-RN1, Q-G2).

## 8. Proposed experiments

None run; each needs Graphics module code the PO has not approved.

- **E-G1 Depth tap:** in `LevelRenderEvents.END_MAIN`, copy depth to a
  debug texture and show it linearized; OpenGL and Vulkan.
- **E-G2 Matrix log:** record final projection (after bobbing) and camera
  position per frame; confirm reprojection of a static scene.
- **E-G3 Jitter toggle:** Halton offsets on the level projection only;
  verify culling, GUI and hand; with and without Sodium.
- **E-G4 Static reprojection:** camera-only motion vectors from depth;
  visualize error on moving entities and water.

## 9. Open questions

- **Q-G8 [Open]:** approve the experiments E-G1 to E-G4 as the start of
  milestone G5, or wait for G1 to G3?
- **Q-G9 [Open]:** is Sodium compatibility a requirement for the first
  temporal experiment, or may it run on vanilla terrain only?

Q-G1 to Q-G7 stay in the [graphics discovery](unified-graphics-rust-vulkan.md#12-open-decisions).

## Sources

Local, Verified: the 26.3 merged client jar in
`.gradle/loom-cache/minecraftMaven/…/26.3/` (`GameRenderer`, `Camera`,
`Projection`, `LevelRenderer`, `LevelTargetBundle`, `RenderTarget`,
`MainTarget`, `RenderPipelines`, `PostChainConfig`, shader sources);
`fabric-rendering-v1` from Fabric API 0.166.2+26.3 (`LevelRenderEvents`,
`LevelRenderContext`).
