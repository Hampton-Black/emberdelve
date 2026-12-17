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

## What Godot draws

`Room._build_floor` uses the public KayKit `floor_tile_small` and its two broken variants.
All three span two model units on each horizontal axis. Their main stone faces are at
Y = 0.05 in the glTF vertex data. Scaling by 0.5 and translating by −0.025 puts that plane
at world Y = 0. The regression in `test_room.gd` allows 0.0001 world units for rounding.
Check the stone faces before admitting a new mesh. The highest vertex can be a rock or wick.

`Room._wear` ranks perimeter squares beside visible rubble first, then pillars, with a
stable hash of room ID, dimensions and square to break ties. Each patch extends at most one
square inward. A door and its surrounding squares keep intact paving. The starting budget
is one patch per 24 perimeter units for `TILED`, 12 for `STONE` and 7 for `CRACKED_STONE`,
rounded up. Wear never changes collision, lighting or picking.

The comparison seeds are `318242053` (tiled crypt), `9` (cracked ruins) and `15` (stone
ruins). For each one, run `./gradlew run --args='--generate 318242053'` in `server/` with
the chosen seed. Inspect the entrance from all four corners and again on return.
