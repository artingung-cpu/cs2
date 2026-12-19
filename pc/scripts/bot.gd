extends CharacterBody3D
class_name EnemyBot

var target: Node3D
var health := 100
var speed := 2.7
var shoot_timer := 1.0
var strafe_sign := 1.0
var body: MeshInstance3D

func _ready():
    _build_body()
    shoot_timer = randf_range(0.6, 1.6)

func _build_body():
    var mat = StandardMaterial3D.new()
    mat.albedo_color = Color(0.34,0.30,0.23)
    mat.roughness = 0.9
    body = _mesh_capsule(0.34, 1.05, Vector3(0,0.95,0), mat)
    _mesh_sphere(0.22, Vector3(0,1.72,0), Color(0.57,0.43,0.32))
    _mesh_capsule(0.10, 0.72, Vector3(-0.43,1.02,0), mat).rotation.z = -0.12
    _mesh_capsule(0.10, 0.72, Vector3(0.43,1.02,0), mat).rotation.z = 0.12
    _mesh_capsule(0.12, 0.82, Vector3(-0.16,0.35,0), mat)
    _mesh_capsule(0.12, 0.82, Vector3(0.16,0.35,0), mat)
    var col = CollisionShape3D.new()
    var shape = CapsuleShape3D.new()
    shape.radius = 0.38
    shape.height = 1.9
    col.shape = shape
    col.position.y = 0.95
    add_child(col)

func _mesh_capsule(radius: float, height: float, pos: Vector3, material: Material) -> MeshInstance3D:
    var m = MeshInstance3D.new()
    var mesh = CapsuleMesh.new()
    mesh.radius = radius
    mesh.height = height
    m.mesh = mesh
    m.material_override = material
    m.position = pos
    add_child(m)
    return m

func _mesh_sphere(radius: float, pos: Vector3, color: Color):
    var m = MeshInstance3D.new()
    var mesh = SphereMesh.new()
    mesh.radius = radius
    mesh.height = radius * 2.0
    m.mesh = mesh
    var mat = StandardMaterial3D.new()
    mat.albedo_color = color
    mat.roughness = 0.86
    m.material_override = mat
    m.position = pos
    add_child(m)

func _physics_process(delta):
    if not is_instance_valid(target):
        return
    var to_player = target.global_position - global_position
    var flat = Vector3(to_player.x, 0, to_player.z)
    var distance = flat.length()
    if distance > 0.01:
        look_at(Vector3(target.global_position.x, global_position.y, target.global_position.z), Vector3.UP)
    shoot_timer -= delta
    if distance > 9.0:
        var dir = flat.normalized()
        velocity.x = dir.x * speed
        velocity.z = dir.z * speed
    else:
        velocity.x = 0
        velocity.z = 0
    if not is_on_floor():
        velocity.y -= 20.0 * delta
    else:
        velocity.y = -0.1
    move_and_slide()
    if shoot_timer <= 0 and distance < 34.0 and _has_line_of_sight():
        shoot_timer = randf_range(0.75, 1.35)
        if target.has_method("take_damage"):
            target.take_damage(randi_range(7, 13))

func _has_line_of_sight() -> bool:
    var a = global_position + Vector3.UP * 1.5
    var b = target.global_position + Vector3.UP * 1.3
    var query = PhysicsRayQueryParameters3D.create(a, b)
    query.exclude = [self]
    var hit = get_world_3d().direct_space_state.intersect_ray(query)
    return hit.is_empty() or hit.collider == target

func take_damage(amount: int):
    health -= amount
    if health <= 0:
        queue_free()
