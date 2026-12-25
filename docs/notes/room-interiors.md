# Room interiors

## What the server places

`SiteFurnisher` reserves the exits, their inward squares and the room's takeables before
`PropPlacer` draws from the kit. Kit order matters. A candle group needs a visible focus
already in the room, so the kits place scenery last.

The original wall draw selects the nearest suitable position beside a sarcophagus or shrine.
A statue or coffin can serve when those positions are full or absent. Candles flank the long
sides of the sarcophagus. A `plaque_candles` also needs a wall. If there is no suitable square,
the group is omitted. Scenery remains walkable and emits no light. Initial spawns avoid it.

Coffins stay against the wall. Rubble starts there and collects along it, clear of the eight
squares around each door. An extra pile with no suitable space is omitted. Generation still
checks reachability with `SpatialValidator`, exit access with `SiteGenerator.exitViolations`
and the whole site with `SiteRules`. A fresh generation can differ from an older build at the
same seed. Replay uses the recorded `SiteLaidOut`.

## White marks in the mine

`WhiteMarks.in` follows the unique path in the recorded `SiteLaidOut` from
the entrance to `equipment-cache`. The stripes mark the next door towards
the cache and, in the last room, the chest itself. The return side and the
hoard branch get no paint. `SiteDresser` gets the fixed detail so its danger
signs can stand alongside it. `DmService` supplies the same description
even on an undressed site or a replay with an older dressing.

`GameEngine.visiblePropsOf` sets `whiteMarks` on the visible door or chest.
`white_marks.gd` draws two strokes on the paving or the lid without a pick
volume. The door tag names the stripes and keeps the usual discovery text.
The paving stays with its room when the door changes hands and dims on
leaving. Taking the chest removes the paint on its lid with it.

## Hidden caches

After composition, `SiteFurnisher.alcove` checks free perimeter squares one step
from each searchable host, then two. It rejects the layout if none fit.
`PropPlacer.wallFacing` puts the back against the stone. The hint names the host.
The recess and `cache` share a square and rotation. The server sends both on reveal.

`PropPlace` seats the bag on the sill at `Alcove.CACHE_SEAT`. The bag is a separate
pick target. The frame lowers with the wall while the sill and bag stay visible.
Taking the bag leaves the empty recess, including on return. A DM marker on
the same square is a separate interaction with its own lifetime.

## How a generated site groups the draw

`RoomComposition.arrange` runs in `SiteFurnisher` before the alcove, spawns and occupants.
It measures depth from the stair or the door back to the parent. The layout visits parents
first, so this is the first exit. The pass consumes no random draws. It keeps prop IDs,
types and actions. It can match one pillar’s appearance to the other in the same pair.

- In a crypt, the sarcophagus faces the entry. The pillars frame the aisle in pairs.
  Up to two fires flank the tomb, or the gold chest in a hoard.
- In ruins, the furniture and supplies form one group along a side wall. A pair of statues
  frames the approach or guards the prize. A lone statue keeps its drawn position.
- Where the Halloween kit supplies a shrine, it goes on the far wall with its companion
  furnishing if present. A lone lantern stays a lantern.
- The objective and gold chest favour the far end, one square in from the wall.
  `SiteFurnisher` uses the same chest for the reliquary, equipment cache and ward.
  `SiteRules` checks that the objective matches the site and is visible and takeable.

A group that would overlap another or crowd an exit keeps its original positions.
Candle groups follow their hosts. If a group of candles cannot be seated again or the
rearrangement disconnects the floor, the room keeps the original draw. The standalone
room generator and authored room definitions skip this pass.

## Optional KayKit dressing

The server draws `crate_stack`, `barrel_stack`, `tool_bucket`, `skull_candle` and
`rubble_overgrown` from the same closed appearance catalog as the existing looks.
The six furniture entries in `ruins.json` repeat bookcase and chair deliberately.
Each keeps its one-third share and the two tables split the last third. Keeping the
first three entries in the same order also preserves which draw goes against a wall.

`appearances.json` pairs the public kit and file with an optional `premium` mesh.
`Appearances.optional_mesh` looks in `premium/runtime/environment` at load time.
The private models are visual alternatives for the same props. Neither version adds
a target, light, inventory item or blocked square.

The fox, horse and stag stand 1.65, 1.70 and 1.90 units tall including their pedestals.
The party stands 1.00 unit tall. `MeshProp.fit` scales each model uniformly to the
smaller of its height and footprint limits. The rearing horse spans 0.98 units
along its longest horizontal axis, just inside its square.

`Room._feature` uses the visible tomb, shrine or work furniture to place details.
The wall behind it can carry patterned banners and inset candles or shelves. Doors,
covered segments and torch positions take priority. The boards under a work area
are five tiles by three, or three by three if a door is close. A shrine can have a
three-by-two rug. Both treatments skip the doorway and its immediate neighbours.
Weeds replace some worn perimeter flags around stores and shrines. Without the
private subset, darker stone replaces timber, broken flags replace weedy ones,
and ordinary walls or shelves stand in for the inset panels. Textiles are omitted.

## Taller walls and doorways

`Room._build_walls` packs each owned run into two-square KayKit bays. The wall
mesh measures 4 × 4 × 1 in the kit and 2 × 2 × 0.5 in the world. The camera
uses the two-unit height for combat fit. The floor and figure scales stay fixed.
Each exit takes its original square. Where both neighbouring squares have stone,
the surround takes another half square on each side. Plain masonry fills short
returns, a narrow lintel fits close exits and a post closes each corner where
the room owns both ends.

`coveredWalls` decides ownership before packing. The stone owner draws the
frame. Only the active room hangs the one-square-wide, 1.375-unit-high leaf
and its brass threshold, including on an entirely covered side (ADR-0010).
`World._target_under` checks those two shapes separately. A click on the trim
leaves the adjacent floor available. The server still decides whether the
party can cross. At shallow pitch the brass sill shortens with the camera ray.
Its projected reach stays below half a tile so it leaves floor centres clear.

`WallBay.cut` measures how far the camera ray from the active floor can reach
at wall height. During exploration each bay and torch uses its direction to the eye.
Combat uses parallel rays. As the view turns, spans in that path lower to a 0.28-unit
base, including perpendicular returns in neighbouring rooms. Windows, banners,
insets and caps move with the stone. The visible torch brackets recede while
their lights stay put. Brackets skip doors and decorated bays. Up to ten fires
are distributed around the remaining mounts. The cut is applied at room entry
and refreshed after a change of lighting.

See the [wall comparison and perspective follow-up](../evidence/m55-taller-walls.md) for generated
examples and the orbit checks.

## Figures behind tall props

`World` caches the fitted world bounds of each `MeshProp` at least 0.9 units tall.
Each frame it traces from each visible living token's lower body toward the eye in
perspective or along the common view axis in orthographic combat. `Token.body_point` caps the ray origin at 0.25 units above the token base so a
public bookcase still fades at the default exploration zoom. The ray follows the figure during a
slide and the camera during a turn. A room
change sets the fade immediately. The bounds include empty space inside irregular
silhouettes, so a narrow statue can fade a little early.

`MeshProp` fades the obstructing instance over 90 ms. `foreground.gdshader` keeps the
bottom 0.23 units solid and blends to 18% opacity at 0.48 units. The full mesh still
casts its shadow. When the view clears, the original surface materials return. This
changes only the view. Picking, server line of sight and movement use the same geometry
and rules as before. See the [rendered checks](../evidence/m55-room-composition.md#foreground-props).

## Floor geometry

`Room._build_floor` uses the public KayKit `floor_tile_small` and its two broken variants.
All three span two model units on each horizontal axis. Their main stone faces are at
Y = 0.05 in the glTF vertex data. Scaling by 0.5 and translating by −0.025 puts that plane
at world Y = 0. The regression in `test_room.gd` allows 0.0001 world units for rounding.
The timber and weedy flags also have their walking surface at 0.05 in the mesh.
Weedy tiles use a Y scale of 0.16 so their highest tips at 0.195 stay below
`BoardOverlay.OVERLAY_Y` (0.03). The textile is 0.004 world units thick.
Check the stone faces before admitting a new mesh. The highest vertex can be a rock or wick.

`Room._wear` ranks perimeter squares beside visible rubble first, then pillars and furniture,
with a stable hash of room ID, dimensions and square to break ties. Each patch extends
at most one square inward. A door and its surrounding squares keep intact paving. The starting budget
is one patch per 24 perimeter units for `TILED`, 12 for `STONE` and 7 for `CRACKED_STONE`,
rounded up. Wear never changes collision, lighting or picking.

`Room._tomb_border` sets a 3 × 5 band of darker stone around a visible sarcophagus,
rotated with the lid. The band uses 12 existing tiles and a local material override.
It is omitted if it would touch the perimeter. No takeable or hidden prop anchors it.
See the [three-site composition comparison](../evidence/m55-room-composition.md).

The floor comparison seeds are `318242053` (tiled crypt), `9` (cracked ruins) and `15` (stone
ruins). For each one, run `./gradlew run --args='--generate 318242053'` in `server/` with
the chosen seed. Inspect the entrance from all four corners and again on return.


[KayKit comparison](../evidence/m55-kaykit-interiors.jpg) shows `0b5c0ae` on the left
and the full set on the right. Rows show the store in 118 depth, the shrine in 158
depth-2 and the tomb in 318242053 objective. These are offline Godot captures with
the exploration camera and the same fighter position in each pair.

For `emberdelve-m55.12`, comparing generated room JSON after removing only the
appearance field found no other differences across 1,010 rooms (seeds 1–200,
15265905 and 318242053). In the 15 rooms of the three comparison sites, four had
plank floors, four had rugs and nine had weedy perimeter flags. The full and public
views both restored the same room details on return. At all four combat corners,
`World.pick_at` returned the expected IDs for 120 character projections and 132
exit and prize projections per configuration. These checks use a scripted fight
and the same offline setup as the [composition review](../evidence/m55-room-composition.md).
