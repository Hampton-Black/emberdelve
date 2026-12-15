---
name: create-creature
description: Create, clean up, rig or evaluate an Emberdelve creature from reference art or a Tripo model through Blender and a Godot comparison scene. Use for the low-poly character asset workflow, shared KayKit rigs, custom quadrupeds and animation previews. Excludes gameplay rules, encounter design and general engine work.
---

# Create an Emberdelve creature

Start from the repository root. Read [art direction](../../../art/ART_DIRECTION.md) and the [pipeline](../../../art/ASSET_PIPELINE.md). Use the goblin for a shared humanoid rig or the owlbear for embedded quadruped clips. Their private reports live under `godot/premium/art/source/`. Verify the private submodule checkout before saving any original reference, raw generation or Blender project. Keep paid models and selected dependencies under `godot/premium/runtime/`. Only explicitly approved game-ready assets belong in the public inventory. Follow the pipeline for separate private and public commits. Follow the user's requested start and end stages.

1. Check the branch, worktree, dirty files, existing versions, tool connections and open Blender and Godot projects. Choose unused source and preview paths. Keep the current token intact during experiments.
2. Pick one coherent pose. Explain the reference choice and any design changes. Preserve supplied art. If a new concept is needed, make a single clean view and agree on the design before spending credits.
3. Reuse an existing generation or supplied GLB when possible. Check the scope of any existing approval. Obtain approval for uncovered charges before submitting. Record the request key and task ID. Poll the same task. A queued export is a separate operation from generation. Store the untouched download and a redacted manifest.
4. Inspect the raw asset in an isolated Blender scene, then edit a duplicate. Measure scale, seams, islands and joint landmarks. Review silhouette, protected details and normals after reduction. Never copy a previous creature's vertex thresholds without measuring.
5. Fit a humanoid to the unchanged KayKit rest pose, or fit a compatible custom rig and embed its clips. Check weights across whole limbs, including fingertips and soles. Save a self-contained Blender source. Export only the active scene's intended rig and mesh.
6. Run the structural check from this skill's directory with `python3 scripts/check_glb.py FILE --rig MODE`. Choose `static`, `Rig_Medium`, `Rig_Large` or `embedded`. Inspect the JSON and compare it with Blender. This check cannot prove deformation quality.
7. Reimport the exact GLB in Godot. Compare against the previous model and Knight, test controls, tracks and motion, then inspect actual rendered poses. Fix failures and rerun both checks. Preserve the evidence and report unresolved issues.
8. Save a short version report with settings, source and output paths, measured counts, validation, costs known or unknown, and next decisions. Keep signed URLs, credentials, caches and intermediate exports out of Git. Follow the requested branch and save scope. Distinguish local commits from remote updates.
