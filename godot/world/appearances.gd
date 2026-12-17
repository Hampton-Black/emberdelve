@tool
extends Object

## Closed kit looks. Same file the server loads from the classpath. The server
## ships an appearance id; this table is how the client finds the mesh. The
## client does not pick one (invariant #1).

const CATALOG_REL := "../server/src/main/resources/content/appearances.json"

static var _cache: Dictionary = {}
static var _loaded := false


static func catalog_path() -> String:
	return ProjectSettings.globalize_path("res://").path_join(CATALOG_REL).simplify_path()


static func all() -> Array:
	_ensure()
	var out: Array = []
	for id in _cache:
		out.append(_with_id(id))
	return out


static func spec_for(id: String) -> Dictionary:
	_ensure()
	if id.is_empty() or not _cache.has(id):
		return {}
	return _with_id(id)


static func of_type(type: String) -> PackedStringArray:
	var ids: PackedStringArray = PackedStringArray()
	for spec in all():
		if String(spec.get("type", "")) == type:
			ids.append(String(spec["id"]))
	return ids


static func default_for(type: String) -> Dictionary:
	var ids := of_type(type)
	if ids.is_empty():
		return {}
	return spec_for(ids[0])


## The catalog always names a public model. Only imported runtime scenes may replace it.
static func optional_mesh(piece: String, fallback: String) -> String:
	if not piece.is_empty() and ResourceLoader.exists(premium_path(piece)):
		return "premium/" + piece
	return fallback


static func premium_path(piece: String) -> String:
	return "res://premium/runtime/environment/%s.gltf" % piece


static func res_path(spec: Dictionary) -> String:
	return resource_for(mesh_path(spec))


static func resource_for(path: String) -> String:
	if path.begins_with("premium/"):
		return premium_path(path.trim_prefix("premium/"))
	if path.begins_with("kaykit_dungeon/"):
		return "res://world/kits/kaykit_dungeon/%s.gltf" % path.trim_prefix("kaykit_dungeon/")
	if path.begins_with("kaykit_halloween/"):
		return "res://world/kits/kaykit_halloween/%s.gltf" % path.trim_prefix("kaykit_halloween/")
	if path.begins_with("ruins/"):
		return "res://world/kits/ruins/%s.glb" % path.trim_prefix("ruins/")
	if path.begins_with("dungeon/"):
		return "res://world/kits/dungeon_props/%s.glb" % path.trim_prefix("dungeon/")
	return ""


static func mesh_path(spec: Dictionary) -> String:
	var kit := String(spec.get("kit", ""))
	var file := String(spec.get("file", ""))
	if kit.is_empty() or file.is_empty():
		return ""
	var prefix := "dungeon" if kit == "dungeon_props" else kit
	return optional_mesh(spec.get("premium", ""), "%s/%s" % [prefix, file])


static func _with_id(id: String) -> Dictionary:
	var spec: Dictionary = (_cache[id] as Dictionary).duplicate()
	spec["id"] = id
	return spec


static func _ensure() -> void:
	if _loaded:
		return
	_loaded = true
	var path := catalog_path()
	if not FileAccess.file_exists(path):
		push_error("appearances: no catalog at %s" % path)
		return
	var parsed = JSON.parse_string(FileAccess.get_file_as_string(path))
	if typeof(parsed) != TYPE_DICTIONARY:
		push_error("appearances: %s is not a JSON object" % path)
		return
	_cache = parsed
