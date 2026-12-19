extends Node3D

const PLAYER = preload("res://scripts/player.gd")
const BOT = preload("res://scripts/bot.gd")
var player
var hud: Label
var bots: Array[Node3D] = []
var round_time := 0.0

func _ready():
    _input_setup()
    _environment()
    _build_dust_sector()
    _spawn_player()
    _spawn_bots()
    _make_hud()

func _input_setup():
    var actions = {"move_forward":KEY_W,"move_back":KEY_S,"move_left":KEY_A,"move_right":KEY_D,"reload":KEY_R}
    for action in actions:
        if not InputMap.has_action(action):
            InputMap.add_action(action)
        var ev = InputEventKey.new()
        ev.physical_keycode = actions[action]
        InputMap.action_add_event(action, ev)

func _environment():
    var world = WorldEnvironment.new()
    var env = Environment.new()
    env.background_mode = Environment.BG_SKY
    var sky = Sky.new()
    var sky_mat = ProceduralSkyMaterial.new()
    sky_mat.sky_top_color = Color(0.18,0.30,0.43)
    sky_mat.sky_horizon_color = Color(0.78,0.67,0.52)
    sky_mat.ground_bottom_color = Color(0.17,0.15,0.12)
    sky_mat.ground_horizon_color = Color(0.55,0.45,0.34)
    sky.sky_material = sky_mat
    env.sky = sky
    env.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
    env.ambient_light_color = Color(0.56,0.54,0.50)
    env.ambient_light_energy = 0.7
    env.tonemap_mode = Environment.TONE_MAPPER_FILMIC
    env.glow_enabled = true
    env.glow_intensity = 0.35
    world.environment = env
    add_child(world)
    var sun = DirectionalLight3D.new()
    sun.rotation_degrees = Vector3(-48,-32,0)
    sun.light_energy = 1.25
    sun.shadow_enabled = true
    sun.directional_shadow_max_distance = 90
    add_child(sun)

func _mat(color: Color, rough := 0.88, metal := 0.0) -> StandardMaterial3D:
    var m = StandardMaterial3D.new()
    m.albedo_color = color
    m.roughness = rough
    m.metallic = metal
    return m

func _block(pos: Vector3, size: Vector3, material: Material, bevel := 0.10):
    var root = StaticBody3D.new()
    root.position = pos
    var mesh = MeshInstance3D.new()
    var b = BoxMesh.new()
    b.size = size
    mesh.mesh = b
    mesh.material_override = material
    root.add_child(mesh)
    var collision = CollisionShape3D.new()
    var shape = BoxShape3D.new()
    shape.size = size
    collision.shape = shape
    root.add_child(collision)
    add_child(root)
    return root

func _cylinder(pos: Vector3, radius: float, height: float, material: Material):
    var m = MeshInstance3D.new()
    var mesh = CylinderMesh.new()
    mesh.top_radius = radius
    mesh.bottom_radius = radius * 1.06
    mesh.height = height
    mesh.radial_segments = 20
    m.mesh = mesh
    m.material_override = material
    m.position = pos
    add_child(m)

func _build_dust_sector():
    var sand = _mat(Color(0.56,0.43,0.29))
    var sandstone = _mat(Color(0.69,0.56,0.40))
    var lightstone = _mat(Color(0.78,0.66,0.49))
    var darkstone = _mat(Color(0.34,0.29,0.23))
    var concrete = _mat(Color(0.39,0.38,0.34))
    var metal = _mat(Color(0.16,0.18,0.17),0.38,0.72)
    _block(Vector3(0,-0.35,0),Vector3(120,0.7,100),sand)
    # Long A approach and outer perimeter
    _block(Vector3(0,3,-23),Vector3(78,6,1.2),sandstone)
    _block(Vector3(-39,3,-7),Vector3(1.2,6,33),sandstone)
    _block(Vector3(39,3,-8),Vector3(1.2,6,32),sandstone)
    # A site courtyard with stepped parapets
    _block(Vector3(23,1.2,-22),Vector3(25,2.4,15),lightstone)
    _block(Vector3(23,2.8,-22),Vector3(22,0.45,12),sandstone)
    # Mid lane and central arch-like connector
    _block(Vector3(0,2.6,1),Vector3(1.0,5.2,30),sandstone)
    _block(Vector3(-9,2.6,13),Vector3(18,5.2,1.0),sandstone)
    _block(Vector3(9,2.6,13),Vector3(18,5.2,1.0),sandstone)
    # B tunnels: staggered corridors, columns and vault-like silhouettes
    _block(Vector3(-24,2.7,21),Vector3(1,5.4,25),darkstone)
    _block(Vector3(-8,2.7,21),Vector3(1,5.4,25),darkstone)
    _block(Vector3(-16,5.2,9),Vector3(17,0.8,1.2),sandstone)
    _block(Vector3(-16,5.2,33),Vector3(17,0.8,1.2),sandstone)
    for z in [12.0,20.0,28.0]:
        _cylinder(Vector3(-23.3,2.3,z),0.72,4.6,sandstone)
        _cylinder(Vector3(-8.7,2.3,z),0.72,4.6,sandstone)
    # B site and raised platform
    _block(Vector3(-16,1.0,40),Vector3(24,2,12),lightstone)
    _block(Vector3(-16,2.1,40),Vector3(20,0.35,9),sandstone)
    # cover, crates, barrels and industrial props
    for p in [Vector3(9,0.9,-4),Vector3(17,0.8,8),Vector3(-1,0.8,31),Vector3(29,0.8,-7)]:
        _block(p,Vector3(2.2,1.8,2.2),darkstone)
    for p in [Vector3(6,0.7,6),Vector3(-28,0.7,31),Vector3(31,0.7,-17)]:
        var barrel = MeshInstance3D.new()
        var bm = CylinderMesh.new()
        bm.top_radius = 0.48
        bm.bottom_radius = 0.48
        bm.height = 1.4
        barrel.mesh = bm
        barrel.material_override = metal
        barrel.position = p
        add_child(barrel)
    # Architectural ribs, trim and ledges add scale and silhouette
    for x in [-35,-27,-19,19,27,35]:
        _block(Vector3(x,3,-22),Vector3(0.35,6.2,1.8),lightstone)
    for z in [15,25,35]:
        _block(Vector3(-16,5.55,z),Vector3(18,0.22,0.28),lightstone)
    # scattered stone slabs and broken low cover
    for i in range(18):
        var slab = MeshInstance3D.new()
        var sm = PrismMesh.new()
        sm.size = Vector3(randf_range(1.0,3.0),randf_range(0.25,0.7),randf_range(1.0,2.2))
        slab.mesh = sm
        slab.material_override = sand if i % 2 == 0 else sandstone
        slab.position = Vector3(randf_range(-35,35),0.05,randf_range(-35,42))
        slab.rotation.y = randf_range(-PI,PI)
        add_child(slab)

func _spawn_player():
    player = PLAYER.new()
    player.position = Vector3(0,0.2,43)
    add_child(player)

func _spawn_bots():
    var positions = [Vector3(-17,0.2,27),Vector3(-10,0.2,34),Vector3(12,0.2,4),Vector3(27,0.2,-12),Vector3(30,0.2,-25),Vector3(-3,0.2,-15)]
    for p in positions:
        var b = BOT.new()
        b.position = p
        b.target = player
        add_child(b)
        bots.append(b)

func _make_hud():
    var layer = CanvasLayer.new()
    add_child(layer)
    hud = Label.new()
    hud.position = Vector2(26,24)
    hud.add_theme_font_size_override("font_size",22)
    hud.add_theme_color_override("font_color",Color(0.93,0.9,0.8))
    layer.add_child(hud)
    var cross = Label.new()
    cross.text = "+"
    cross.set_anchors_and_offsets_preset(Control.PRESET_CENTER)
    cross.add_theme_font_size_override("font_size",28)
    cross.add_theme_color_override("font_color",Color(0.95,0.92,0.78))
    layer.add_child(cross)

func _process(_delta):
    if not is_instance_valid(player) or not is_instance_valid(hud):
        return
    var alive = 0
    for b in bots:
        if is_instance_valid(b):
            alive += 1
    hud.text = "DUST SECTOR   |   HP %d     AMMO %d / %d     HOSTILES %d     [R] RELOAD" % [player.health,player.ammo,player.reserve,alive]
    if player.health <= 0:
        hud.text += "\nELIMINATED  |  ESC then restart"
