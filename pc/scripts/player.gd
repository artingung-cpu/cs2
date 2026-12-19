extends CharacterBody3D
class_name FPSPlayer

@export var speed := 6.2
@export var mouse_sens := 0.0018
@export var max_health := 100
var health := 100
var ammo := 30
var reserve := 90
var reloading := false
var pitch := 0.0
var fire_cooldown := 0.0
var reload_timer := 0.0
var camera: Camera3D
var gun: Node3D
var hud: Label

func _ready():
    Input.mouse_mode = Input.MOUSE_MODE_CAPTURED
    var col = CollisionShape3D.new()
    var capsule = CapsuleShape3D.new()
    capsule.radius = 0.38
    capsule.height = 1.8
    col.shape = capsule
    col.position.y = 0.9
    add_child(col)
    camera = Camera3D.new()
    camera.position.y = 1.62
    camera.current = true
    add_child(camera)
    _make_weapon()

func _make_weapon():
    gun = Node3D.new()
    gun.position = Vector3(0.28, -0.28, -0.55)
    camera.add_child(gun)
    _part(gun, Vector3(0.13,0.12,0.48), Vector3(0,0,-0.12), Color(0.12,0.14,0.13))
    _part(gun, Vector3(0.055,0.055,0.54), Vector3(0,0,-0.56), Color(0.08,0.09,0.08))
    _part(gun, Vector3(0.09,0.24,0.13), Vector3(0,-0.17,-0.13), Color(0.16,0.13,0.10))
    _part(gun, Vector3(0.09,0.19,0.16), Vector3(0,-0.02,0.12), Color(0.10,0.11,0.10))

func _part(parent: Node3D, size: Vector3, pos: Vector3, color: Color):
    var m = MeshInstance3D.new()
    var mesh = BoxMesh.new()
    mesh.size = size
    m.mesh = mesh
    var mat = StandardMaterial3D.new()
    mat.albedo_color = color
    mat.metallic = 0.55
    mat.roughness = 0.48
    m.material_override = mat
    m.position = pos
    parent.add_child(m)

func _unhandled_input(event):
    if event is InputEventMouseMotion and Input.mouse_mode == Input.MOUSE_MODE_CAPTURED:
        rotate_y(-event.relative.x * mouse_sens)
        pitch = clamp(pitch - event.relative.y * mouse_sens, -1.45, 1.45)
        camera.rotation.x = pitch
    if event is InputEventKey and event.pressed and event.keycode == KEY_ESCAPE:
        Input.mouse_mode = Input.MOUSE_MODE_VISIBLE
    if event is InputEventMouseButton and event.pressed and event.button_index == MOUSE_BUTTON_LEFT:
        if Input.mouse_mode != Input.MOUSE_MODE_CAPTURED:
            Input.mouse_mode = Input.MOUSE_MODE_CAPTURED
        else:
            shoot()

func _physics_process(delta):
    fire_cooldown = maxf(0.0, fire_cooldown - delta)
    if reloading:
        reload_timer -= delta
        if reload_timer <= 0.0:
            var needed = 30 - ammo
            var take = mini(needed, reserve)
            ammo += take
            reserve -= take
            reloading = false
    var input_dir = Input.get_vector("move_left","move_right","move_forward","move_back")
    var direction = (transform.basis * Vector3(input_dir.x,0,input_dir.y)).normalized()
    velocity.x = direction.x * speed
    velocity.z = direction.z * speed
    if not is_on_floor():
        velocity.y -= 22.0 * delta
    else:
        velocity.y = -0.2
    move_and_slide()
    if Input.is_action_just_pressed("reload") and not reloading and ammo < 30 and reserve > 0:
        reloading = true
        reload_timer = 1.8
    if gun:
        gun.position.y = -0.28 + sin(Time.get_ticks_msec() * 0.009) * (0.008 if direction.length() > 0.1 else 0.002)

func shoot():
    if fire_cooldown > 0 or reloading:
        return
    if ammo <= 0:
        return
    ammo -= 1
    fire_cooldown = 0.105
    var from = camera.global_position
    var to = from + -camera.global_transform.basis.z * 120.0
    var query = PhysicsRayQueryParameters3D.create(from, to)
    query.exclude = [self]
    var hit = get_world_3d().direct_space_state.intersect_ray(query)
    if hit and hit.collider.has_method("take_damage"):
        hit.collider.take_damage(34)
    if gun:
        gun.position.z = -0.48
        var tween = create_tween()
        tween.tween_property(gun, "position:z", -0.55, 0.09)

func take_damage(amount: int):
    health = maxi(0, health - amount)
