# M6 hex scale study, 2026-12-19

[Open the interactive comparison](hex/prototype.html) in a browser. Use the arrows to
change kits at the same camera angle. Hide the markers to judge the art alone.

## The original pieces

![Eight stock tiles and combinations at their full depth](hex/plain.jpg)

The top row uses `hex_grass` alone, then with `trees_A_large`, `hills_B_trees` and
`mountain_A_grass_trees`. The bottom row uses `hex_water`, `hex_river_A_curvy`,
`hex_river_crossing_A` with `building_bridge_A`, and `hex_road_B`.

## Party placement

The [stock region](hex/stock-region.jpg), [mixed region](hex/mix-region.jpg) and
[custom region](hex/built-region.jpg) share the layout below. The party has moved one hex
east from the starting tent. The Adventurers Knight in `Idle_A` stands at the centre
of the forest hex on a gold-rimmed base 0.664 units across, about a third of the tile.
The stock example leaves a gap between two smaller premade groups. The other examples
leave a central clearing. The figure represents the party at map scale.

![Forest Nature scenery at travel distance](hex/mix-road.jpg)

For each treatment, a Blender script sampled the Knight's silhouette from 12 bearings
30° apart at each of three pitches. The perspective camera looked at a point 0.48 units
above the tile from a distance of 11.97 units. Rays through a 41 by 51 grid at 0.022-unit
spacing at the focus plane first tested the posed Knight alone, then the entire scene.
The table gives the lowest percentage of Knight hits still visible across the 12 bearings.
It excludes the base. This measures one occupied tile without fading foreground objects.

| Pitch | Stock | Mixed | Custom |
|---|---:|---:|---:|
| 25° | 84.8% | 80.2% | 67.6% |
| 43° | 97.6% | 98.2% | 88.0% |
| 58° | 100% | 100% | 99.3% |

## What zoom changes

The [close view](hex/mix-near.jpg) keeps the same miniature and the surrounding hexes.
The [on-foot example](hex/glade.jpg) instead stages one small place within a six-mile
hex using the Forest Nature trees and Medieval Hexagon props. The markers and text are
illustrative. M6 currently provides local play in sites and road fights. Investigating
signs in a separate playable clearing would expand that scope.

## First comparison

These are Blender studies of the local KayKit Medieval Hexagon 1.0.1 and Forest Nature 1.0
packs. The layout is hand-placed. The buildings stand in for sites. The trees represent
stands of woodland, and the structures are large enough to pick out at region scale.

![Woodland and crossing at three levels of detail](hex-comparison.jpg)

The OBJ vertices of `hex_grass` span 2 units across the flats. Measured from ground level,
`tree_single_A` rises 1.09 units and `Tree_4_A_Color1` rises 4.93. All three columns keep
the same footprint and shorten the base below ground for display.

- **Stock KayKit** uses `trees_A_large` and `building_bridge_A` on the kit tiles.
- **Scaled scenery** places Forest Nature trees 0.245–0.46 units tall along a winding
  track. The crossing keeps the original bridge and adds trees and rocks to the banks.
- **Custom terrain** adds stepped outcrops and a lookout. The river is 43% of its
  original width with a timber bridge and paths to both ends.

## The same 37 hexes from above

![Scaled Forest Nature scenery and a stock crossing](hex-map.jpg)

![Smaller woodland clusters, raised ground and a narrow crossing](hex-detail.jpg)

For this example a breadth-first search counted hex steps from the tent at axial (0, 0).
It excluded mountains, deep water and river hexes except the bridge at (−1, 1), which
connected only its two ends. The red castle at (−3, 3) took three steps. The blue chapel
at (2, −1) took two, then another five to the castle. The unmarked site at (−2, 0)
took two. This checks the illustration only. The generator has its own phase 1 checks.
