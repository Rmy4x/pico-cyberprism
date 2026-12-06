package com.cyberprism.spatial.ecs

import com.cyberprism.spatial.engine.NodeState
import com.cyberprism.spatial.engine.TopologyEdge
import com.cyberprism.spatial.engine.TopologyNode
import com.cyberprism.spatial.state.CyberPrismUiState
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.core.container.SpatialViewEntityManager
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Manages the procedural 3D cyber-topology scene graph inside PICO SpatialView.
 */
class TopologySceneController {
    companion object {
        private const val SCENE_SCALE = 0.28f
    }

    private data class PulsePacket(
        val edge: TopologyEdge,
        val fromPos: Vector3,
        val toPos: Vector3,
        val entity: ModelEntity,
    )

    private var rootEntity: Entity? = null
    private var builtScenarioId: String? = null
    private var selectionHalo: ModelEntity? = null
    private var attachedCalloutRef: Entity? = null

    private val nodeEntities = mutableMapOf<String, ModelEntity>()
    private val nodeBasePositions = mutableMapOf<String, Vector3>()
    private val shieldEntities = mutableMapOf<String, ModelEntity>()
    private val edgeEntities = mutableListOf<Pair<TopologyEdge, ModelEntity>>()
    private val pulsePackets = mutableListOf<PulsePacket>()

    private val matPulseOrb by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.36f, 0.22f, 1.0f))
        }
    }

    private val physicsMat by lazy { PhysicsMaterialResource() }

    private val matHealthy by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.12f, 0.89f, 0.81f, 1.0f))
            setEmissiveColor(Color4(0.04f, 0.36f, 0.34f, 1.0f))
            setMetallic(0.25f)
            setRoughness(0.32f)
        }
    }

    private val matAlert by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.69f, 0.13f, 1.0f))
            setEmissiveColor(Color4(0.45f, 0.28f, 0.02f, 1.0f))
            setMetallic(0.2f)
            setRoughness(0.35f)
        }
    }

    private val matCompromised by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.23f, 0.36f, 1.0f))
            setEmissiveColor(Color4(0.85f, 0.08f, 0.20f, 1.0f))
            setMetallic(0.15f)
            setRoughness(0.25f)
        }
    }

    private val matIsolated by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.23f, 0.51f, 0.96f, 1.0f))
            setEmissiveColor(Color4(0.10f, 0.30f, 0.65f, 1.0f))
            setMetallic(0.45f)
            setRoughness(0.22f)
        }
    }

    private val matEdgeNormal by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.29f, 0.44f, 0.65f, 1.0f))
        }
    }

    private val matEdgeThreat by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.20f, 0.33f, 1.0f))
        }
    }

    private val matSelectionHalo by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.99f, 0.88f, 0.28f, 1.0f))
        }
    }

    private val matShieldRing by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.22f, 0.74f, 0.97f, 1.0f))
        }
    }

    private val matPedestalRing by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.08f, 0.32f, 0.44f, 1.0f))
        }
    }

    fun sync(content: SpatialViewEntityManager, state: CyberPrismUiState, calloutEntity: Entity?) {
        val snapshot = state.snapshot ?: return

        if (builtScenarioId != snapshot.scenarioId || rootEntity == null) {
            rebuildScene(content, snapshot.scenarioId, snapshot.nodes, snapshot.edges)
        }

        val root = rootEntity ?: return

        for (node in snapshot.nodes) {
            nodeEntities[node.id]?.let { entity ->
                setEntityMaterial(entity, materialForState(node.state))
                val pulseScale = when (node.state) {
                    NodeState.COMPROMISED -> 1.0f + 0.14f * sin(state.animPhase * 6.283f)
                    NodeState.ALERT -> 1.0f + 0.07f * sin(state.animPhase * 4.2f)
                    else -> 1.0f
                }
                transformOf(entity).setScaleVector(Vector3(pulseScale, pulseScale, pulseScale))
            }
            shieldEntities[node.id]?.let { ring ->
                val active = (node.state == NodeState.ISOLATED)
                ring.enabled = active
                if (active) {
                    transformOf(ring).setQuaternion(
                        Quat(Vector3(0f, 1f, 0f), state.animPhase * 1.4f)
                    )
                }
            }
        }

        val activeEdgeSet = snapshot.edges
            .filter { it.activeThreat }
            .map { it.from to it.to }
            .toSet()

        for ((edge, edgeEntity) in edgeEntities) {
            val isThreat = (edge.from to edge.to) in activeEdgeSet
            setEntityMaterial(edgeEntity, if (isThreat) matEdgeThreat else matEdgeNormal)
        }

        pulsePackets.forEachIndexed { idx, pkt ->
            val isThreat = (pkt.edge.from to pkt.edge.to) in activeEdgeSet
            pkt.entity.enabled = isThreat
            if (isThreat) {
                val t = (state.animPhase * 1.15f + idx * 0.29f) % 1.0f
                val px = pkt.fromPos.x + (pkt.toPos.x - pkt.fromPos.x) * t
                val py = pkt.fromPos.y + (pkt.toPos.y - pkt.fromPos.y) * t
                val pz = pkt.fromPos.z + (pkt.toPos.z - pkt.fromPos.z) * t
                transformOf(pkt.entity).setPosition(Vector3(px, py, pz))
            }
        }

        val selectedPos = snapshot.selectedNodeId?.let { nodeBasePositions[it] }
        selectionHalo?.let { halo ->
            if (selectedPos != null) {
                halo.enabled = true
                transformOf(halo).apply {
                    setPosition(selectedPos)
                    val tilt = Quat(Vector3(1f, 0f, 0f), (PI / 2.0).toFloat() + 0.25f * sin(state.animPhase * 2.5f))
                    val spin = Quat(Vector3(0f, 1f, 0f), state.animPhase * 1.8f)
                    setQuaternion((spin * tilt).normalize())
                }
            } else {
                halo.enabled = false
            }
        }

        if (calloutEntity != null) {
            if (attachedCalloutRef !== calloutEntity) {
                attachedCalloutRef = calloutEntity
                root.addChild(calloutEntity)
            }
            val selectedNode = snapshot.nodes.firstOrNull { it.id == snapshot.selectedNodeId }
            if (state.showLabels && selectedNode != null && selectedPos != null) {
                calloutEntity.enabled = true
                transformOf(calloutEntity).apply {
                    setPosition(Vector3(selectedPos.x, selectedPos.y + 0.085f, selectedPos.z))
                    setScaleVector(Vector3(1.4f, 1.4f, 1.4f))
                }
            } else {
                calloutEntity.enabled = false
            }
        }

        val yawQuat = Quat(Vector3(0f, 1f, 0f), state.yawRadians)
        val pitchQuat = Quat(Vector3(1f, 0f, 0f), state.pitchRadians)
        transformOf(root).apply {
            setPosition(Vector3(0f, -0.02f, 0f))
            setQuaternion((yawQuat * pitchQuat).normalize())
            setScaleVector(Vector3(state.zoomScale, state.zoomScale, state.zoomScale))
        }
    }

    fun dispose() {
        attachedCalloutRef = null
        rootEntity?.destroy(recursively = true)
        rootEntity = null
        builtScenarioId = null
        selectionHalo = null
        nodeEntities.clear()
        nodeBasePositions.clear()
        shieldEntities.clear()
        edgeEntities.clear()
        pulsePackets.clear()
    }

    private fun rebuildScene(
        content: SpatialViewEntityManager,
        scenarioId: String,
        nodes: List<TopologyNode>,
        edges: List<TopologyEdge>,
    ) {
        attachedCalloutRef = null
        rootEntity?.destroy(recursively = true)
        nodeEntities.clear()
        nodeBasePositions.clear()
        shieldEntities.clear()
        edgeEntities.clear()
        pulsePackets.clear()

        val root = Entity().apply {
            setName("cyberprism_root")
            components.set(TransformComponent())
        }
        content.addEntity(root)
        rootEntity = root
        builtScenarioId = scenarioId

        // Studio key light illuminating PBR nodes & crown-jewel cubes
        val keyLight = Entity().apply {
            setName("cyberprism_key_light")
            components.set(
                TransformComponent().apply {
                    setQuaternion(
                        (Quat(Vector3(1f, 0f, 0f), -0.65f) * Quat(Vector3(0f, 1f, 0f), 0.45f)).normalize()
                    )
                }
            )
            components.set(DirectionalLightComponent(Color4(0.92f, 0.97f, 1.0f, 1.0f), 1.6f))
        }
        root.addChild(keyLight)

        // Subtle holographic pedestal ring anchoring the spatial topology volume on the XZ plane.
        val pedestal = ModelEntity(
            MeshResource.createTorus(outerRingRadius = 0.28f, innerRingRadius = 0.272f),
            matPedestalRing,
        ).apply {
            setName("pedestal_ring")
            transformOf(this).apply {
                setPosition(Vector3(0f, -0.21f, 0f))
                setQuaternion(Quat(Vector3(1f, 0f, 0f), (PI / 2.0).toFloat()))
            }
        }
        root.addChild(pedestal)

        for (node in nodes) {
            val scaledPos = Vector3(
                node.pos.x * SCENE_SCALE,
                node.pos.y * SCENE_SCALE,
                node.pos.z * SCENE_SCALE,
            )
            nodeBasePositions[node.id] = scaledPos

            val radius = 0.022f + node.criticality.coerceIn(1, 5) * 0.003f
            val mesh = when (node.role) {
                "crown_jewel", "identity", "vault", "model_core" ->
                    MeshResource.createBox(
                        size = Vector3(radius * 1.85f, radius * 1.85f, radius * 1.85f),
                        cornerRadius = radius * 0.35f,
                    )
                "firewall", "defense", "gateway", "egress_proxy" ->
                    MeshResource.createCylinder(height = radius * 1.9f, radius = radius * 0.95f)
                else ->
                    MeshResource.createSphere(radius = radius)
            }

            val nodeEntity = ModelEntity(mesh, materialForState(node.state)).apply {
                setName("node:${node.id}")
                transformOf(this).setPosition(scaledPos)
                components.set(
                    CollisionComponent(
                        collisionShape = listOf(ShapeResource.createSphere(radius * 1.55f)),
                        physicsMaterial = physicsMat,
                    )
                )
                components.set(InteractableComponent())
                components.set(HoverEffectComponent())
            }
            root.addChild(nodeEntity)
            nodeEntities[node.id] = nodeEntity

            val shieldEntity = ModelEntity(
                MeshResource.createTorus(
                    outerRingRadius = radius * 1.55f,
                    innerRingRadius = radius * 1.32f,
                ),
                matShieldRing,
            ).apply {
                setName("shield:${node.id}")
                enabled = (node.state == NodeState.ISOLATED)
                transformOf(this).setPosition(scaledPos)
            }
            root.addChild(shieldEntity)
            shieldEntities[node.id] = shieldEntity
        }

        val posById = nodeBasePositions
        for (edge in edges) {
            val a = posById[edge.from] ?: continue
            val b = posById[edge.to] ?: continue
            val dx = b.x - a.x
            val dy = b.y - a.y
            val dz = b.z - a.z
            val len = sqrt(dx * dx + dy * dy + dz * dz)
            if (len < 1e-4f) continue

            val midpoint = Vector3((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f, (a.z + b.z) * 0.5f)
            val dir = Vector3(dx / len, dy / len, dz / len)
            val mat = if (edge.activeThreat) matEdgeThreat else matEdgeNormal

            // NOTE: createCylinder expects (height, radius) in PICO Spatial SDK 6.3.4.
            val edgeEntity = ModelEntity(
                MeshResource.createCylinder(height = len, radius = 0.0038f),
                mat,
            ).apply {
                setName("edge:${edge.from}->${edge.to}")
                transformOf(this).apply {
                    setPosition(midpoint)
                    setQuaternion(quatFromUpTo(dir))
                }
            }
            root.addChild(edgeEntity)
            edgeEntities += (edge to edgeEntity)

            val pulseOrb = ModelEntity(
                MeshResource.createSphere(radius = 0.011f),
                matPulseOrb,
            ).apply {
                setName("pulse:${edge.from}->${edge.to}")
                enabled = edge.activeThreat
                transformOf(this).setPosition(a)
            }
            root.addChild(pulseOrb)
            pulsePackets += PulsePacket(edge = edge, fromPos = a, toPos = b, entity = pulseOrb)
        }

        val halo = ModelEntity(
            MeshResource.createTorus(outerRingRadius = 0.056f, innerRingRadius = 0.049f),
            matSelectionHalo,
        ).apply {
            setName("selection_halo")
            enabled = false
            transformOf(this).setQuaternion(Quat(Vector3(1f, 0f, 0f), (PI / 2.0).toFloat()))
        }
        root.addChild(halo)
        selectionHalo = halo
    }

    private fun materialForState(state: NodeState): Material = when (state) {
        NodeState.HEALTHY -> matHealthy
        NodeState.ALERT -> matAlert
        NodeState.COMPROMISED -> matCompromised
        NodeState.ISOLATED -> matIsolated
    }

    private fun setEntityMaterial(entity: Entity, material: Material) {
        entity.components[ModelComponent::class.java]?.materials?.let { mats ->
            if (mats.size > 0) {
                mats[0] = material
            }
        }
    }

    private fun transformOf(entity: Entity): TransformComponent =
        entity.components[TransformComponent::class.java]
            ?: TransformComponent().also { entity.components.set(it) }

    private fun quatFromUpTo(dir: Vector3): Quat {
        val dot = dir.y.coerceIn(-1f, 1f)
        if (dot > 0.9999f) return Quat()
        if (dot < -0.9999f) return Quat(Vector3(1f, 0f, 0f), PI.toFloat())
        // cross((0, 1, 0), (dx, dy, dz)) = (dz, 0, -dx)
        val cx = dir.z
        val cz = -dir.x
        val cLen = sqrt(cx * cx + cz * cz)
        if (cLen < 1e-6f) return Quat()
        val axis = Vector3(cx / cLen, 0f, cz / cLen)
        val angle = acos(dot)
        return Quat(axis, angle).normalize()
    }
}
