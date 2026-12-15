# Creature asset pipeline

Use this guide from the Emberdelve repository root. Start a new chat in the checkout that contains the project skill. Example request

> Use $create-creature for the attached creature. Compare the references with the Knight. Reuse the current rig where it fits, preserve the raw asset, and take it through a standalone Godot preview. Ask before any paid work.

For a free rehearsal, use an existing source GLB and skip generation. The [goblin study](source/goblin/v2/README.md) covers shared animations. The [owlbear study](source/owlbear/v2/README.md) covers a fitted quadruped with embedded clips.

## 1. Locate the project and source

Run `git worktree list` and `git status -sb`. Verify the Blender scene and Godot project's absolute directory independently. An editor connection can point to another checkout. Compare the open project with the target before writing anything. Use a separate scene or background process. Preserve unsaved work.

| Purpose | Path from repository root |
| --- | --- |
| Original references and previous generations | `art/source/<creature>/refs/` and `tripo/` |
| Versioned source, report and review media | `art/source/<creature>/vN/` |
| Isolated preview and candidate GLB | `godot/dev/<creature>_vN/` |
| Existing token animation selection | `godot/world/tokens/token.gd` |
| Shared animation files | `godot/world/kits/characters/kaykit_animations/` |
| Existing humanoid fit helper | `art/tools/fit_to_kaykit_rig.py` |

Choose a fresh version before writing. Keep gameplay assets in place until integration is requested.

## 2. Reference and Tripo

Follow [art direction](ART_DIRECTION.md). Check the pose against the intended skeleton. Save the chosen single image as `concept.png`. For a first pass like these studies, use HD 3.1, standard geometry and texture, delight on, PBR and quads off. The two source limits were 16k and 18k triangles. Prefer testing a 1K base color at board scale before increasing resolution. Treat these as starting points.

Check approval for each chargeable operation. State uncertainty where the connector cannot quote an exact price. Record a unique idempotency key tied to the intended submission, the image hash, settings, job and model IDs. Keep keys for retries of the same request only. If a call times out, recover its status before submitting anything else. A completed model can still have a queued export. Poll by export task ID and request another export only within approval. Never regenerate a finished model to fix a download.

Verify the downloaded GLB by opening it, record its SHA-256 and keep it as `raw.glb`. Use `generation.json` in either study as the manifest pattern. Omit signed download links and credentials. A finished task alone does not verify a local file.

## 3. Blender inspection and cleanup

1. Import the raw GLB into a fresh scene. Record orientation, triangle count, dimensions, material inputs and texture resolution. Hide the original and edit a duplicate. Inspect front, side, back, top and underside.
2. Test a tiny weld on a disposable mesh before repairing holes. UV seams split vertex entries. These two models closed at 0.000001 Blender units. Retain per-corner UVs and inspect the textured result. Review disconnected pieces and non-manifold edges before further edits.
3. Align the soles and facing, then measure joints and silhouette landmarks. Protect high-value regions during simplification. Reduce in stages, compare at the same camera angle and undo changes that distort the face. About 6,000 triangles matched these comparisons with the 5,800-triangle Knight.
4. Clear stale imported normals and test angle-based shading. Use 19° and 24° only as reference points. Check thin points, winding, unwanted intersections, materials and ground contact after every structural change.

## 4. Choose a motion source

| Build | Fit and export | Godot behavior |
| --- | --- | --- |
| Standard humanoid | Match the unchanged Knight-compatible rest skeleton. Export `Rig_Medium` with skin and no actions. | Shared medium library |
| Broad upright body | Measure against the large rest pose. Export `Rig_Large` with skin and no actions. | Shared large library |
| Custom body | Adapt a compatible skeleton. Bake the four named clips on that rig. | Imported AnimationPlayer with `idle` takes precedence |

For a shared rig, move the mesh to the bones. Keyed translations can undo edits to the rest pose. Inspect the existing fit helper before running it in a disposable Blender file. It expects a matching reference armature and can remove objects from a same-named collection. Set fresh input, output and object names. Its automatic weights are a starting point. The goblin study uses measured regional weights instead.

Normalize the strongest four influences at most. Check for unweighted vertices, opposite-side limb weights and torso weights on fingertips. For four-legged rigs, check all four chains and sample the lowest vertices throughout the gait. Preserve a stable head and face. Scrub the attack at full reach and the last death frame.

Save a packed Blender source containing only the study. Export the active scene and selected skinned mesh and armature, Y up. For custom clips use named NLA tracks and forced sampling. Inspect for extra scenes, duplicate rigs and unwanted numerical suffixes.

## 5. Validate in Godot

Use the executable appropriate to your installation. On macOS the standard app binary is shown below. Run from the repository root. Use an isolated checkout for bulk import if an editor is open.

```sh
CHECK=.agents/skills/create-creature/scripts/check_glb.py
python3 "$CHECK" godot/dev/goblin_v2/Goblin_v2.glb --rig Rig_Medium
python3 "$CHECK" art/source/owlbear/v2/Owlbear_v2.glb --rig embedded
GODOT=/Applications/Godot.app/Contents/MacOS/Godot
"$GODOT" --headless --path godot --import
"$GODOT" --headless --path godot --script res://dev/goblin_v2/check.gd
"$GODOT" --path godot res://dev/goblin_v2/preview.tscn
```

The Python check reads GLB metadata. Confirm material references, topology, bone transforms and actual deformation separately. Reimport a replaced GLB explicitly if Godot shows a stale pose. Look for the final zero-failures line as well as the exit status.

Use the goblin scene as a comparison template. Match the original, candidate and Knight on one floor. Adapt the asset paths, proportions, labels, animation binding and tests to the new body. For embedded motion use the imported player. Test `idle` and `walk` looping, `attack-melee-right` and `die` playing once. Verify all track targets, nonzero bone motion, pause, turning and cycle wrap. Check actual engine frames for stretched fingers, foot sliding, clipping and profile readability. A valid skeleton can still deform badly.

## 6. Deliver

Save the concept, manifest, unmodified source, packed working file, candidate, required Godot sidecars, report and selected evidence. Review the diff for leaked local paths, unrelated imports and caches. Record exact test outcomes, limitations and where the commit lives. A standalone preview leaves live token selection, movement speed, collisions and encounters unchanged. Review those separately for a gameplay rollout.
