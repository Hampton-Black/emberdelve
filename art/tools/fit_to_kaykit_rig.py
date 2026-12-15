# Fit a Tripo humanoid onto a KayKit rig (Rig_Medium or Rig_Large) and export it for Godot.
#
# Run inside Blender (Blender Lab MCP execute_blender_code). Set the four names at the top.
# Needs an object named Rig_Medium_KnightRef in the open file: the KayKit Rig_Medium armature,
# in rest pose, from the KayKit Knight or any Rig_Medium character.
#
# Why the mesh moves and the rig does not: every KayKit Rig_Medium clip keys translation on
# every bone, so a skeleton stretched to fit a mesh is pulled back to KayKit proportions by the
# first frame of any clip. The mesh is warped onto the unchanged rest pose instead.
#
# Steps: orient (arms along X, facing -Y) -> scale so the arms sit at the rig's shoulder height
# -> piecewise warp (legs, torso, arm length, leg spacing) -> weld seam-split vertices ->
# automatic weights -> fix-ups by mesh island (weapon to the hand, head to head, clothing and
# small parts copy the nearest body vertex) -> export the collection as GLB.
import bpy, bmesh, math, mathutils
from mathutils.geometry import intersect_point_line

SRC = globals().get("SRC", "")          # Tripo GLB
OUT = globals().get("OUT", "")          # Godot GLB to write
NAME = globals().get("NAME", "Model")   # mesh object name
WEAPON_SIDE = globals().get("WEAPON_SIDE", "r")  # "r"/"l": hand holding a weapon; None
FLIP = globals().get("FLIP", False)
# Cut the weapon off instead of skinning it: the game hangs a KayKit weapon on handslot.
DROP_WEAPON = globals().get("DROP_WEAPON", False)
# Rotate drooping (A-pose) arms up to the rig's level arms. Opt-in: a weapon held low
# reads as a drooped arm, and the goblin and zombie fit better without it.
ARM_RAISE = globals().get("ARM_RAISE", False)
# Heights, as fractions of the rig's shoulder, between which anything past the torso is arm.
# Widen for thick-limbed creatures, whose arms otherwise split into warped and unwarped halves.
ARM_BAND = globals().get("ARM_BAND", (0.72, 1.28))

# Which KayKit rig: "Medium" (heroes, goblin, zombie, ghoul) or "Large" (broad bodies such as
# the owlbear, whose torso is wider than Rig_Medium's shoulders). Each needs a reference
# armature in rest pose in the open file: Rig_Medium_KnightRef, Rig_Large_Ref.
RIG = globals().get("RIG", "Medium")
RIG_NAME = "Rig_" + RIG
REF = {"Medium": "Rig_Medium_KnightRef", "Large": "Rig_Large_Ref"}[RIG]

# Rest-pose landmarks, armature space, read off the reference rig.
_b = bpy.data.objects[REF].data.bones
SHOULDER_Z = _b["upperarm.l"].head_local.z
HIP_JOINT_Z = _b["upperleg.l"].head_local.z
SHOULDER_X = _b["upperarm.l"].head_local.x
HAND_TIP_X = _b["hand.l"].tail_local.x * 1.023
LEG_X = _b["upperleg.l"].head_local.x
U = SHOULDER_Z / 1.108   # rig size against Rig_Medium, for the few absolute distances below


def islands(me):
    bm = bmesh.new(); bm.from_mesh(me); bm.verts.ensure_lookup_table()
    seen = [-1] * len(bm.verts); out = []
    for v in bm.verts:
        if seen[v.index] >= 0:
            continue
        st = [v]; seen[v.index] = len(out); m = []
        while st:
            a = st.pop(); m.append(a.index)
            for e in a.link_edges:
                b = e.other_vert(a)
                if seen[b.index] < 0:
                    seen[b.index] = len(out); st.append(b)
        out.append(m)
    bm.free()
    return seen, out


def run():
    coll = bpy.data.collections.get(NAME + "_build") or bpy.data.collections.new(NAME + "_build")
    if coll.name not in bpy.context.scene.collection.children:
        bpy.context.scene.collection.children.link(coll)
    coll.hide_viewport = False  # parent_set silently does nothing on hidden objects
    lc = bpy.context.view_layer.layer_collection.children.get(coll.name)
    if lc is not None:
        lc.exclude = False; lc.hide_viewport = False
    for o in list(coll.objects):
        bpy.data.objects.remove(o)
    before = set(bpy.data.objects)
    bpy.ops.import_scene.gltf(filepath=SRC)
    ob = [o for o in bpy.data.objects if o not in before and o.type == 'MESH'][0]
    for o in [o for o in bpy.data.objects if o not in before]:
        for c in list(o.users_collection):
            c.objects.unlink(o)
        if o is ob:
            coll.objects.link(o)
        else:
            bpy.data.objects.remove(o)
    ob.name = NAME; ob.data.name = NAME
    me = ob.data
    W0 = ob.matrix_world.copy(); ob.matrix_world = mathutils.Matrix.Identity(4)
    for v in me.vertices:
        v.co = W0 @ v.co

    # weld first: Tripo splits at UV seams, and unwelded islands tear under heat weights
    bm = bmesh.new(); bm.from_mesh(me)
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=0.0005)
    bm.to_mesh(me); bm.free(); me.update()

    # orient: arm span on X, facing -Y
    vs = [v.co for v in me.vertices]
    span = lambda i: max(c[i] for c in vs) - min(c[i] for c in vs)
    rot = mathutils.Matrix.Identity(4)
    if span(1) > span(0):
        rot = mathutils.Matrix.Rotation(-math.pi / 2, 4, 'Z')
        vs = [rot @ c for c in vs]
    # Tripo faces its model along +X when the arms lie on Y; FLIP turns it round if a
    # model ever arrives facing the other way. Judge by a close-up render, not by geometry:
    # boots, ears and big crania all defeat a heuristic.
    if FLIP:
        rot = mathutils.Matrix.Rotation(math.pi, 4, 'Z') @ rot
    for v in me.vertices:
        v.co = rot @ v.co
    vs = [v.co.copy() for v in me.vertices]
    H = max(c.z for c in vs)

    # Raise A-posed arms to the rig's T-pose. Rig_Medium's arms rest level, and the clips
    # rotate from there: a drooped arm would droop further in every pose. Pivot where the
    # arm leaves the body (first slice out from the centre with nothing near the floor).
    raised = 0.0
    half0 = max(abs(c.x) for c in vs)
    sx = None
    for f in [i / 40 for i in range(6, 30)]:
        sl = [c.z for c in vs if abs(abs(c.x) - f * half0) < 0.02 * half0]
        if sl and min(sl) > 0.35 * H:
            sx = f * half0; sz = sorted(sl)[len(sl) // 2]
            break
    hand = [c for c in vs if abs(c.x) > 0.9 * half0]
    if ARM_RAISE and sx is not None and hand:
        hz = sum(c.z for c in hand) / len(hand); hx = sum(abs(c.x) for c in hand) / len(hand)
        theta = math.atan2(sz - hz, hx - sx)
        if theta > math.radians(12):
            raised = math.degrees(theta)
            ramp = 0.12 * half0
            for v in me.vertices:
                ax = abs(v.co.x)
                if ax <= sx or v.co.z < 0.35 * H:
                    continue
                a = theta * min(1.0, (ax - sx) / ramp)
                dx, dz = ax - sx, v.co.z - sz
                nx = dx * math.cos(a) - dz * math.sin(a); nz = dx * math.sin(a) + dz * math.cos(a)
                v.co.x = math.copysign(sx + nx, v.co.x); v.co.z = sz + nz
            me.update()
            vs = [v.co.copy() for v in me.vertices]
            H = max(c.z for c in vs)

    # landmarks
    half = max(abs(c.x) for c in vs)
    # arm height from the hands, not a band: ears and a raised weapon sit in any band.
    # Take the lower of the two hands, since a weapon lifts the side that holds it.
    def hand_z(sign):
        tip = [c.z for c in vs if sign * c.x > 0.88 * half]
        return sorted(tip)[len(tip) // 2] if tip else None
    arm_z = min(z for z in (hand_z(1), hand_z(-1)) if z is not None)
    mid = [c for c in vs if abs(c.x) < 0.015 * half and 0.08 * H < c.z < arm_z]
    crotch = min(c.z for c in mid) if mid else 0.3 * H
    torso = [c for c in vs if abs(c.z - (crotch + arm_z) / 2) < 0.02 * H]
    torso_x = sorted(abs(c.x) for c in torso)
    shoulder = torso_x[int(len(torso_x) * 0.9)] if torso_x else 0.15 * half
    legs = [c for c in vs if c.z < 0.1 * H]
    leg_x = sum(abs(c.x) for c in legs) / len(legs)

    s = SHOULDER_Z / arm_z
    hip = (crotch + 0.12 * (arm_z - crotch)) * s
    sh = shoulder * s; tip = half * s; lx = leg_x * s
    k_arm = (HAND_TIP_X - sh) / max(tip - sh, 1e-6)
    k_leg = LEG_X / max(lx, 1e-6)

    seen, isl = islands(me)
    boxes = []
    for m in isl:
        cs = [me.vertices[i].co * s for i in m]
        boxes.append(([min(c[j] for c in cs) for j in range(3)], [max(c[j] for c in cs) for j in range(3)]))
    order = sorted(range(len(isl)), key=lambda i: -len(isl[i]))
    sign = -1 if WEAPON_SIDE == "r" else 1
    weapon = set()       # whole islands that are the weapon
    hand_island = None   # the island the weapon hand belongs to
    if WEAPON_SIDE:
        weapon = {i for i in range(len(isl))
                  if sign * boxes[i][0][0] > 0.75 * tip and sign * boxes[i][1][0] > 0.75 * tip}
        if not weapon:  # weapon welded to the hand: find it by position on the hand's island
            k = max(range(len(me.vertices)), key=lambda j: sign * me.vertices[j].co.x)
            hand_island = seen[k]
    arm_band = (SHOULDER_Z * ARM_BAND[0], SHOULDER_Z * ARM_BAND[1])

    for v in me.vertices:
        x, y, z = v.co * s
        i = seen[v.index]
        in_arm = arm_band[0] < z < arm_band[1] or i in weapon
        if in_arm and abs(x) > sh:
            x = math.copysign(SHOULDER_X + (abs(x) - sh) * k_arm, x)
        if z < hip:
            z = z * (HIP_JOINT_Z / hip)
        elif z < SHOULDER_Z:
            z = HIP_JOINT_Z + (z - hip) * ((SHOULDER_Z - HIP_JOINT_Z) / (SHOULDER_Z - hip))
        if z < 0.75 * U:
            # Slide the legs to the rig's hip spacing rather than scaling x: scaling thinned a
            # wide-stanced owlbear's legs to sticks. Fades to nothing at the midline.
            t = 1.0 if z < 0.5 * U else (0.75 * U - z) / (0.25 * U)
            x = x + math.copysign((LEG_X - lx) * t * min(1.0, abs(x) / max(lx, 1e-6)), x)
        v.co = mathutils.Vector((x, y, z))
    me.update()

    if DROP_WEAPON and weapon:
        bm = bmesh.new(); bm.from_mesh(me); bm.verts.ensure_lookup_table()
        bmesh.ops.delete(bm, geom=[bm.verts[k] for k in range(len(bm.verts)) if seen[k] in weapon],
                         context='VERTS')
        bm.to_mesh(me); bm.free(); me.update()
        seen, isl = islands(me)
        weapon = set()

    ref = bpy.data.objects[REF]
    old = bpy.data.objects.get(RIG_NAME)
    if old is not None:
        bpy.data.objects.remove(old)
    rig = ref.copy(); rig.data = ref.data.copy(); rig.name = RIG_NAME
    rig.animation_data_clear(); rig.parent = None
    rig.location = (0, 0, 0); rig.rotation_euler = (0, 0, 0); rig.scale = (1, 1, 1)
    for pb in rig.pose.bones:
        pb.matrix_basis = mathutils.Matrix.Identity(4)
    coll.objects.link(rig)

    vl = bpy.context.view_layer
    for o in vl.objects:
        o.select_set(False)
    ob.select_set(True); rig.select_set(True); vl.objects.active = rig
    bpy.ops.object.parent_set(type='ARMATURE_AUTO')
    if ob.parent is not rig or 'head' not in ob.vertex_groups:
        raise RuntimeError("automatic weights did not bind; is the collection visible?")

    VG = ob.vertex_groups
    for n in ('root', 'handslot.l', 'handslot.r'):
        if n in VG:
            VG.remove(VG[n])
    names = [g.name for g in VG]
    W = [{VG[g.group].name: g.weight for g in v.groups if g.weight > 1e-4} for v in me.vertices]
    bones = {b.name: (b.head_local.copy(), b.tail_local.copy()) for b in rig.data.bones if b.name in names}

    def nearest_bone(p):
        best, bd = None, 9.0
        for n, (h, t) in bones.items():
            q, f = intersect_point_line(p, h, t); f = max(0, min(1, f))
            d = (p - (h + (t - h) * f)).length
            if d < bd:
                bd, best = d, n
        return best

    neck = bones['head'][0].z + 0.06 * U
    fist_top = SHOULDER_Z + 0.10 * U
    for v in me.vertices:
        i = seen[v.index]
        blade = (i == hand_island and sign * v.co.x > 0.75 * HAND_TIP_X and v.co.z > fist_top)
        if i in weapon or blade:
            W[v.index] = {'hand.' + WEAPON_SIDE: 1.0}
        elif v.co.z > neck and not (i == hand_island and sign * v.co.x > 0.6 * U):
            W[v.index] = {'head': 1.0}
        elif not W[v.index]:
            W[v.index] = {nearest_bone(v.co): 1.0}

    big = {i for i in range(len(isl)) if len(isl[i]) > 0.08 * len(me.vertices) and i not in weapon}
    src = [k for k in range(len(me.vertices)) if seen[k] in big]
    kd = mathutils.kdtree.KDTree(len(src))
    for k in src:
        kd.insert(me.vertices[k].co, k)
    kd.balance()
    # Rigid bits (teeth, buckles, claws apart from the hand) move as one: the whole island
    # takes the weights found at its centre, and anything centred in the skull is head.
    # Per-vertex copying split a ghoul's teeth between the jaw and the neck.
    rigid = {}
    for i, m in enumerate(isl):
        if i in weapon or i in big or len(m) > 0.05 * len(me.vertices):
            continue
        c = sum((me.vertices[k].co for k in m), mathutils.Vector()) / len(m)
        if c.z > bones['head'][0].z:
            rigid[i] = {'head': 1.0}
        else:
            rigid[i] = dict(W[kd.find(c)[1]])
    for v in me.vertices:
        i = seen[v.index]
        if i in rigid:
            W[v.index] = dict(rigid[i])
            continue
        if i in weapon or i in big or v.co.z > neck:
            continue
        _, k, _ = kd.find(v.co)
        W[v.index] = dict(W[k])

    # Clear by index: removing through v.groups' own elements skips every other one,
    # which left stray arm weights on teeth.
    for v in me.vertices:
        for gid in [g.group for g in v.groups]:
            VG[gid].remove([v.index])
    for v in me.vertices:
        w = W[v.index]; t = sum(w.values())
        for n, x in w.items():
            VG[n].add([v.index], x / t, 'REPLACE')

    bpy.ops.export_scene.gltf(filepath=OUT, collection=coll.name, use_active_collection=False,
                              export_format='GLB', export_animations=False, export_skins=True,
                              export_yup=True, export_apply=False)
    return {"scale": round(s, 3), "arm_z": round(arm_z, 3), "crotch": round(crotch, 3),
            "shoulder": round(sh, 3), "tip": round(tip, 3), "k_arm": round(k_arm, 3),
            "k_leg": round(k_leg, 3), "islands": len(isl), "weapon": sorted(weapon),
            "big": sorted(big), "verts": len(me.vertices),
            "hand_island": hand_island, "flip": FLIP, "raised_deg": round(raised, 1)}


result = run()
