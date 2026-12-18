@tool
extends Node3D

## A recess cut into the wall. Local +Z is into the wall; the face it mounts on is
## WALL_FACE — half a square in, less half the wall's depth. That figure belongs to
## the wall kit, which is why it is computed here rather than baked.
##
## @tool so the preview draws it the way the game does; see `_editing_myself`.

const WALL_FACE := 0.5 - Room.WALL_DEPTH / 2.0
# Keep the lintel below the wall shelves and leave the sill visible over a cut.
const ALCOVE_HEIGHT := 0.5
const ALCOVE_WIDTH := 0.73
const SILL_DEPTH := 0.36
const SILL_TOP := WallBay.BASE - 0.035
const CACHE_SEAT := Vector3(0, SILL_TOP, WALL_FACE - SILL_DEPTH / 2.0)


## True while this node is the scene open in the editor, rather than an instance of it built by
## editor tooling. `_ready` below writes to transforms that belong to the .tscn, so running it on
## the scene being edited would bake computed positions into the authored file on the next save.
## Building an instance somewhere else — which is all the preview does — is safe.
func _editing_myself() -> bool:
	if not Engine.is_editor_hint():
		return false
	var tree := get_tree()
	return tree != null and tree.edited_scene_root == self


func _ready() -> void:
	if _editing_myself():
		return
	var inner := get_node_or_null("Inner") as Node3D
	if inner == null:
		return
	inner.scale = Vector3(ALCOVE_WIDTH, ALCOVE_HEIGHT, ALCOVE_WIDTH)
	var face := WALL_FACE / ALCOVE_WIDTH
	_at(inner.get_node_or_null("Back"), 0.0, 0.56, face - 0.02)
	_at(inner.get_node_or_null("JambLeft"), -0.35, 0.56, face - 0.085)
	_at(inner.get_node_or_null("JambRight"), 0.35, 0.56, face - 0.085)
	_at(inner.get_node_or_null("Lintel"), 0.0, 0.93, face - 0.09)
	$Sill.position = CACHE_SEAT - Vector3.UP * $Sill.mesh.size.y * 0.5
	_at(inner.get_node_or_null("Lamp"), 0.0, 0.815, face - 0.11)
	$Glow.position = Vector3(0, 0.47, WALL_FACE - 0.28)


## The lip stays below the cut wall. Lower the frame behind it so the
## back of the recess never hides the bag when viewed from outside.
func set_wall_view(floor_rect: Rect2, eye: Vector3, perspective: bool) -> void:
	var plane := global_position + global_basis.z * 0.5
	var ray := eye - plane if perspective else eye
	var cut := WallBay.cut(plane, absf(global_basis.x.x) > 0.5, 1.0, floor_rect, ray)
	$Inner.scale.y = ALCOVE_HEIGHT * maxf(0.001, 1.0 - cut)
	$Inner.visible = cut < 1.0


func _at(node: Node3D, x: float, y: float, z: float) -> void:
	if node == null:
		return
	node.position = Vector3(x, y, z)
