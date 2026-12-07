package com.cyberprism.spatial.ecs

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import com.cyberprism.spatial.engine.NodeState
import com.cyberprism.spatial.engine.TopologyEdge
import com.cyberprism.spatial.engine.TopologyNode
import com.cyberprism.spatial.state.CyberPrismUiState
import com.pico.spatial.core.container.SpatialViewEntityManager
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.ObjectAudioComponent
import com.pico.spatial.core.ecs.ParticleComponent
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.particle.ParticleBlendingMode
import com.pico.spatial.core.ecs.particle.ParticleColorGradient
import com.pico.spatial.core.ecs.particle.ParticleColorVaryingProperty
import com.pico.spatial.core.ecs.particle.ParticleEmitterShape
import com.pico.spatial.core.ecs.particle.ParticleEmitterShapeType
import com.pico.spatial.core.ecs.particle.ParticleFacingMode
import com.pico.spatial.core.ecs.particle.ParticleFloatVaryingProperty
import com.pico.spatial.core.ecs.particle.ParticleType
import com.pico.spatial.core.ecs.particle.ParticleVaryingPropertyType
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Manages the procedural V2.0 3D cyber-topology scene graph inside PICO SpatialView:
 * multi-part PBR cyber architecture, horizontal multi-tier holographic radar pedestal,
 * dynamic point lighting, GPU particles, predictive next-hop forecast laser,
 * and native ObjectAudioComponent 3D spatial audio.
 */
class TopologySceneController {
    companion object {
        private const val SCENE_SCALE = 0.235f
        private const val PEDESTAL_Y = -0.168f
    }

    private data class NodeVisuals(
        val container: Entity,
        val role: String,
        val statusCore: ModelEntity,
        val statusAccent: ModelEntity?,
    )

    private data class ShieldRig(
        val group: Entity,
        val ringA: ModelEntity,
        val ringB: ModelEntity,
    )

    private data class TrafficPacket(
        val edge: TopologyEdge,
        val fromPos: Vector3,
        val toPos: Vector3,
        val threatOrbA: ModelEntity,
        val threatOrbB: ModelEntity,
        val healthyOrb: ModelEntity,
    )

    private var rootEntity: Entity? = null
    private var builtScenarioId: String? = null
    private var selectionHalo: ModelEntity? = null
    private var pedestalOuterRing: ModelEntity? = null
    private var pedestalInnerRing: ModelEntity? = null
    private var dynamicThreatLight: Entity? = null
    private var threatParticleEntity: Entity? = null
    private var ambientParticleEntity: Entity? = null
    private var forecastArcEntity: ModelEntity? = null
    private var forecastOrbEntity: ModelEntity? = null
    private var spatialAudioBeacon: Entity? = null
    private var attachedCalloutRef: Entity? = null

    private val nodeVisuals = mutableMapOf<String, NodeVisuals>()
    private val nodeBasePositions = mutableMapOf<String, Vector3>()
    private val shieldRigs = mutableMapOf<String, ShieldRig>()
    private val edgeEntities = mutableListOf<Pair<TopologyEdge, ModelEntity>>()
    private val trafficPackets = mutableListOf<TrafficPacket>()

    private var glowTexture: TextureResource? = null
    private val audioResources = ConcurrentHashMap<String, AudioResource>()
    @Volatile private var audioInitialized = false
    private var lastPlayedAudioSeq = -1L
    private var lastAudioPlayTimeMs = 0L

    private val appliedNodeMaterials = mutableMapOf<String, Material>()
    private val appliedEdgeMaterials = mutableMapOf<String, Material>()
    private var lastFocalKey: String? = null
    private var lastCalloutKey: String? = null

    private val physicsMat by lazy {
        PhysicsMaterialResource().apply {
            runCatching { toGlobal() }
        }
    }

    // Globally cached primitive meshes (zero synchronous MeshResource IPC during scenario switches)
    private val meshPedestalDisc by lazy { MeshResource.createCylinder(height = 0.0025f, radius = 0.264f).apply { runCatching { toGlobal() } } }
    private val meshPedestalOuter by lazy { MeshResource.createTorus(outerRingRadius = 0.272f, innerRingRadius = 0.264f).apply { runCatching { toGlobal() } } }
    private val meshPedestalInner by lazy { MeshResource.createTorus(outerRingRadius = 0.174f, innerRingRadius = 0.168f).apply { runCatching { toGlobal() } } }
    private val meshAxisX by lazy { MeshResource.createBox(Vector3(0.51f, 0.0018f, 0.0022f)).apply { runCatching { toGlobal() } } }
    private val meshAxisZ by lazy { MeshResource.createBox(Vector3(0.0022f, 0.0018f, 0.51f)).apply { runCatching { toGlobal() } } }
    private val meshEdgeUnit by lazy { MeshResource.createCylinder(height = 1.0f, radius = 0.0036f).apply { runCatching { toGlobal() } } }
    private val meshForecastEdgeUnit by lazy { MeshResource.createCylinder(height = 1.0f, radius = 0.0046f).apply { runCatching { toGlobal() } } }
    private val meshTetherUnit by lazy { MeshResource.createCylinder(height = 1.0f, radius = 0.0012f).apply { runCatching { toGlobal() } } }
    private val meshThreatOrbA by lazy { MeshResource.createSphere(radius = 0.0105f).apply { runCatching { toGlobal() } } }
    private val meshThreatOrbB by lazy { MeshResource.createSphere(radius = 0.0085f).apply { runCatching { toGlobal() } } }
    private val meshHealthyOrb by lazy { MeshResource.createSphere(radius = 0.0052f).apply { runCatching { toGlobal() } } }
    private val meshForecastOrb by lazy { MeshResource.createSphere(radius = 0.0115f).apply { runCatching { toGlobal() } } }
    private val meshSelectionHalo by lazy { MeshResource.createTorus(outerRingRadius = 0.056f, innerRingRadius = 0.049f).apply { runCatching { toGlobal() } } }
    private val meshUnitSphere by lazy { MeshResource.createSphere(radius = 1.0f).apply { runCatching { toGlobal() } } }
    private val meshUnitCylinder by lazy { MeshResource.createCylinder(height = 1.0f, radius = 1.0f).apply { runCatching { toGlobal() } } }
    private val meshUnitCone by lazy { MeshResource.createCone(height = 1.0f, radius = 1.0f).apply { runCatching { toGlobal() } } }
    private val meshUnitBoxBase by lazy { MeshResource.createBox(Vector3(1.0f, 1.0f, 1.0f), 0.14f).apply { runCatching { toGlobal() } } }
    private val meshUnitBoxCore by lazy { MeshResource.createBox(Vector3(1.0f, 1.0f, 1.0f), 0.22f).apply { runCatching { toGlobal() } } }
    private val meshUnitTorusAccent by lazy { MeshResource.createTorus(outerRingRadius = 1.24f, innerRingRadius = 1.10f).apply { runCatching { toGlobal() } } }
    private val meshUnitShieldOuter by lazy { MeshResource.createTorus(outerRingRadius = 1.80f, innerRingRadius = 1.66f).apply { runCatching { toGlobal() } } }
    private val meshUnitShieldInner by lazy { MeshResource.createTorus(outerRingRadius = 1.64f, innerRingRadius = 1.52f).apply { runCatching { toGlobal() } } }

    private val matChassisDark by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.08f, 0.13f, 0.22f, 1.0f))
            setEmissiveColor(Color4(0.01f, 0.03f, 0.07f, 1.0f))
            setMetallic(0.80f)
            setRoughness(0.24f)
            toGlobal()
        }
    }

    private val matHealthyCyan by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.10f, 0.90f, 0.82f, 1.0f))
            setEmissiveColor(Color4(0.06f, 0.44f, 0.40f, 1.0f))
            setMetallic(0.25f)
            setRoughness(0.26f)
            toGlobal()
        }
    }

    private val matHealthyCrownGold by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.98f, 0.80f, 0.24f, 1.0f))
            setEmissiveColor(Color4(0.42f, 0.28f, 0.04f, 1.0f))
            setMetallic(0.55f)
            setRoughness(0.20f)
            toGlobal()
        }
    }

    private val matHealthyDecoyViolet by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.68f, 0.36f, 0.98f, 1.0f))
            setEmissiveColor(Color4(0.32f, 0.14f, 0.56f, 1.0f))
            setMetallic(0.30f)
            setRoughness(0.25f)
            toGlobal()
        }
    }

    private val matAlert by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.69f, 0.12f, 1.0f))
            setEmissiveColor(Color4(0.55f, 0.32f, 0.02f, 1.0f))
            setMetallic(0.20f)
            setRoughness(0.28f)
            toGlobal()
        }
    }

    private val matCompromised by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.20f, 0.34f, 1.0f))
            setEmissiveColor(Color4(0.90f, 0.08f, 0.20f, 1.0f))
            setMetallic(0.18f)
            setRoughness(0.22f)
            toGlobal()
        }
    }

    private val matIsolated by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.22f, 0.56f, 0.99f, 1.0f))
            setEmissiveColor(Color4(0.14f, 0.42f, 0.82f, 1.0f))
            setMetallic(0.45f)
            setRoughness(0.20f)
            toGlobal()
        }
    }

    private val matShieldForcefield by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.20f, 0.80f, 1.0f, 1.0f))
            setEmissiveColor(Color4(0.12f, 0.55f, 0.88f, 1.0f))
            setOpacity(0.24f)
            setMetallic(0.10f)
            setRoughness(0.12f)
            toGlobal()
        }
    }

    private val matShieldRing by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.28f, 0.86f, 1.0f, 1.0f))
            toGlobal()
        }
    }

    private val matEdgeNormal by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.22f, 0.42f, 0.62f, 1.0f))
            toGlobal()
        }
    }

    private val matEdgeThreat by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.18f, 0.33f, 1.0f))
            toGlobal()
        }
    }

    private val matEdgeForecast by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.72f, 0.14f, 1.0f))
            toGlobal()
        }
    }

    private val matPulseThreat by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.30f, 0.22f, 1.0f))
            toGlobal()
        }
    }

    private val matPulseHealthy by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.20f, 0.94f, 0.88f, 1.0f))
            toGlobal()
        }
    }

    private val matPulseForecast by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.82f, 0.24f, 1.0f))
            toGlobal()
        }
    }

    private val matSelectionHalo by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.99f, 0.88f, 0.26f, 1.0f))
            toGlobal()
        }
    }

    private val matPedestalOuter by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.14f, 0.72f, 0.92f, 1.0f))
            toGlobal()
        }
    }

    private val matPedestalInner by lazy {
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.08f, 0.46f, 0.66f, 1.0f))
            toGlobal()
        }
    }

    private val matPedestalDisc by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.03f, 0.26f, 0.46f, 1.0f))
            setEmissiveColor(Color4(0.02f, 0.16f, 0.30f, 1.0f))
            setOpacity(0.18f)
            setMetallic(0.15f)
            setRoughness(0.25f)
            toGlobal()
        }
    }

    private val matDropLine by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.18f, 0.72f, 0.92f, 1.0f))
            setEmissiveColor(Color4(0.08f, 0.36f, 0.52f, 1.0f))
            setOpacity(0.32f)
            toGlobal()
        }
    }

    fun sync(
        content: SpatialViewEntityManager,
        state: CyberPrismUiState,
        calloutEntity: Entity?,
        animPhase: Float = state.animPhase,
    ) {
        val snapshot = state.snapshot ?: return

        if (builtScenarioId != snapshot.scenarioId || rootEntity == null) {
            rebuildScene(content, snapshot.scenarioId, snapshot.nodes, snapshot.edges)
        }

        val root = rootEntity ?: return

        pedestalOuterRing?.let {
            transformOf(it).setQuaternion(Quat(Vector3(0f, 1f, 0f), animPhase * 0.28f))
        }
        pedestalInnerRing?.let {
            transformOf(it).setQuaternion(Quat(Vector3(0f, 1f, 0f), -animPhase * 0.42f))
        }

        for (node in snapshot.nodes) {
            nodeVisuals[node.id]?.let { vis ->
                val coreMat = materialForNode(node.state, vis.role)
                if (appliedNodeMaterials[node.id] !== coreMat) {
                    appliedNodeMaterials[node.id] = coreMat
                    setEntityMaterial(vis.statusCore, coreMat)
                    vis.statusAccent?.let { setEntityMaterial(it, coreMat) }
                }

                if (node.state == NodeState.COMPROMISED || node.state == NodeState.ALERT) {
                    val pulseScale = if (node.state == NodeState.COMPROMISED) {
                        1.0f + 0.16f * sin(animPhase * 6.5f)
                    } else {
                        1.0f + 0.08f * sin(animPhase * 4.2f)
                    }
                    transformOf(vis.container).setScaleVector(Vector3(pulseScale, pulseScale, pulseScale))
                } else {
                    transformOf(vis.container).setScaleVector(Vector3(1.0f, 1.0f, 1.0f))
                }
                if (vis.role == "crown_jewel" || vis.role == "vault" || vis.role == "decoy") {
                    val baseTilt = if (vis.role == "decoy") 0f else 0.7854f
                    val spin = Quat(Vector3(0f, 1f, 0f), animPhase * 0.85f)
                    val tilt = Quat(Vector3(1f, 0f, 0f), baseTilt)
                    transformOf(vis.statusCore).setQuaternion((spin * tilt).normalize())
                }
            }

            shieldRigs[node.id]?.let { rig ->
                val active = (node.state == NodeState.ISOLATED)
                if (rig.group.selfEnabled != active) {
                    rig.group.enabled = active
                }
                if (active) {
                    transformOf(rig.ringA).setQuaternion(
                        (Quat(Vector3(0f, 1f, 0f), animPhase * 1.55f) *
                            Quat(Vector3(1f, 0f, 0f), 0.48f)).normalize()
                    )
                    transformOf(rig.ringB).setQuaternion(
                        (Quat(Vector3(0f, 1f, 0f), -animPhase * 1.25f) *
                            Quat(Vector3(0f, 0f, 1f), -0.58f)).normalize()
                    )
                }
            }
        }

        // Dynamic point light + GPU threat particles track most critical compromised/alert node
        val focalThreatNode = snapshot.nodes.firstOrNull { it.state == NodeState.COMPROMISED }
            ?: snapshot.nodes.firstOrNull { it.state == NodeState.ALERT }
        val focalThreatPos = focalThreatNode?.let { nodeBasePositions[it.id] }
        val focalKey = focalThreatNode?.let { "${it.id}:${it.state.name}" } ?: "NONE"

        if (lastFocalKey != focalKey) {
            lastFocalKey = focalKey
            dynamicThreatLight?.let { lightEnt ->
                val plc = lightEnt.components[PointLightComponent::class.java]
                if (focalThreatNode != null && focalThreatPos != null && plc != null) {
                    transformOf(lightEnt).setPosition(
                        Vector3(focalThreatPos.x, focalThreatPos.y + 0.05f, focalThreatPos.z)
                    )
                    if (focalThreatNode.state == NodeState.COMPROMISED) {
                        plc.color = Color4(1.0f, 0.18f, 0.30f, 1.0f)
                        plc.intensity = 340f
                    } else {
                        plc.color = Color4(1.0f, 0.70f, 0.16f, 1.0f)
                        plc.intensity = 240f
                    }
                } else if (plc != null) {
                    transformOf(lightEnt).setPosition(Vector3(0f, -0.14f, 0f))
                    plc.color = Color4(0.16f, 0.86f, 0.96f, 1.0f)
                    plc.intensity = 220f
                }
            }
            threatParticleEntity?.let { pEnt ->
                if (focalThreatPos != null) {
                    pEnt.enabled = true
                    transformOf(pEnt).setPosition(focalThreatPos)
                } else {
                    pEnt.enabled = false
                }
            }
        }

        val activeEdgeSet = snapshot.edges
            .filter { it.activeThreat }
            .map { it.from to it.to }
            .toSet()

        val forecast = snapshot.nextStepForecast
        val forecastTargetIsolated = forecast?.let { f ->
            snapshot.nodes.firstOrNull { it.id == f.targetId }?.state == NodeState.ISOLATED
        } ?: true
        val forecastPair = if (forecast != null && !forecastTargetIsolated) {
            forecast.sourceId to forecast.targetId
        } else {
            null
        }

        for ((edge, edgeEntity) in edgeEntities) {
            val edgeKeyStr = "${edge.from}->${edge.to}"
            val key = edge.from to edge.to
            val mat = when {
                key in activeEdgeSet -> matEdgeThreat
                key == forecastPair -> matEdgeForecast
                else -> matEdgeNormal
            }
            if (appliedEdgeMaterials[edgeKeyStr] !== mat) {
                appliedEdgeMaterials[edgeKeyStr] = mat
                setEntityMaterial(edgeEntity, mat)
            }
        }

        // Dynamic next-hop forecast laser & orb (supports cross-node jumps like edge -> dmz_web)
        if (forecastPair != null) {
            val fromPos = nodeBasePositions[forecastPair.first]
            val toPos = nodeBasePositions[forecastPair.second]
            if (fromPos != null && toPos != null) {
                val dx = toPos.x - fromPos.x
                val dy = toPos.y - fromPos.y
                val dz = toPos.z - fromPos.z
                val len = sqrt(dx * dx + dy * dy + dz * dz)
                if (len > 1e-4f) {
                    val mid = Vector3((fromPos.x + toPos.x) * 0.5f, (fromPos.y + toPos.y) * 0.5f, (fromPos.z + toPos.z) * 0.5f)
                    val dir = Vector3(dx / len, dy / len, dz / len)
                    forecastArcEntity?.let { arc ->
                        if (!arc.selfEnabled) arc.enabled = true
                        transformOf(arc).apply {
                            setPosition(mid)
                            setQuaternion(quatFromUpTo(dir))
                            setScaleVector(Vector3(1f, len, 1f))
                        }
                    }
                    forecastOrbEntity?.let { orb ->
                        if (!orb.selfEnabled) orb.enabled = true
                        val t = (animPhase * 0.92f) % 1.0f
                        transformOf(orb).setPosition(
                            Vector3(
                                fromPos.x + dx * t,
                                fromPos.y + dy * t,
                                fromPos.z + dz * t,
                            )
                        )
                    }
                }
            }
        } else {
            forecastArcEntity?.let { if (it.selfEnabled) it.enabled = false }
            forecastOrbEntity?.let { if (it.selfEnabled) it.enabled = false }
        }

        trafficPackets.forEachIndexed { idx, pkt ->
            val isThreat = (pkt.edge.from to pkt.edge.to) in activeEdgeSet
            if (pkt.threatOrbA.selfEnabled != isThreat) pkt.threatOrbA.enabled = isThreat
            if (pkt.threatOrbB.selfEnabled != isThreat) pkt.threatOrbB.enabled = isThreat
            if (pkt.healthyOrb.selfEnabled == isThreat) pkt.healthyOrb.enabled = !isThreat

            val dx = pkt.toPos.x - pkt.fromPos.x
            val dy = pkt.toPos.y - pkt.fromPos.y
            val dz = pkt.toPos.z - pkt.fromPos.z

            if (isThreat) {
                val tA = (animPhase * 1.25f + idx * 0.23f) % 1.0f
                val tB = (tA + 0.5f) % 1.0f
                transformOf(pkt.threatOrbA).setPosition(
                    Vector3(pkt.fromPos.x + dx * tA, pkt.fromPos.y + dy * tA, pkt.fromPos.z + dz * tA)
                )
                transformOf(pkt.threatOrbB).setPosition(
                    Vector3(pkt.fromPos.x + dx * tB, pkt.fromPos.y + dy * tB, pkt.fromPos.z + dz * tB)
                )
            } else {
                val tH = (animPhase * 0.48f + idx * 0.37f) % 1.0f
                transformOf(pkt.healthyOrb).setPosition(
                    Vector3(pkt.fromPos.x + dx * tH, pkt.fromPos.y + dy * tH, pkt.fromPos.z + dz * tH)
                )
            }
        }

        // Selection Halo stays horizontal (no bogus PI/2 flip) with gentle wobble
        val selectedPos = snapshot.selectedNodeId?.let { nodeBasePositions[it] }
        selectionHalo?.let { halo ->
            if (selectedPos != null) {
                if (!halo.selfEnabled) halo.enabled = true
                transformOf(halo).apply {
                    setPosition(selectedPos)
                    val wobble = Quat(Vector3(1f, 0f, 0f), 0.16f * sin(animPhase * 2.6f))
                    val spin = Quat(Vector3(0f, 1f, 0f), animPhase * 1.9f)
                    setQuaternion((spin * wobble).normalize())
                }
            } else {
                if (halo.selfEnabled) halo.enabled = false
            }
        }

        // Smart callout placement so upper perimeter nodes never collide with the top HUD banner
        if (calloutEntity != null) {
            if (attachedCalloutRef !== calloutEntity) {
                attachedCalloutRef = calloutEntity
                root.addChild(calloutEntity)
            }
            val selectedNode = snapshot.nodes.firstOrNull { it.id == snapshot.selectedNodeId }
            val calloutKey = "${state.showLabels}:${selectedNode?.id.orEmpty()}"
            if (lastCalloutKey != calloutKey) {
                lastCalloutKey = calloutKey
                if (state.showLabels && selectedNode != null && selectedPos != null) {
                    calloutEntity.enabled = true
                    val calloutPos = if (selectedPos.y > 0.10f) {
                        Vector3(selectedPos.x + 0.11f, selectedPos.y - 0.015f, selectedPos.z + 0.03f)
                    } else {
                        Vector3(selectedPos.x, selectedPos.y + 0.088f, selectedPos.z + 0.03f)
                    }
                    transformOf(calloutEntity).apply {
                        setPosition(calloutPos)
                        setScaleVector(Vector3(1.22f, 1.22f, 1.22f))
                    }
                } else {
                    calloutEntity.enabled = false
                }
            }
        }

        // Trigger real 3D HRTF Spatial Audio via PICO ObjectAudioComponent on emitter position
        val cue = snapshot.lastAudioCue
        if (cue != null && cue.seq > lastPlayedAudioSeq) {
            lastPlayedAudioSeq = cue.seq
            if (state.spatialAudioEnabled) {
                playSpatialAudioCue(cue.cueType, cue.emitterPos.x, cue.emitterPos.y, cue.emitterPos.z)
            }
        }

        val yawQuat = Quat(Vector3(0f, 1f, 0f), state.yawRadians)
        val pitchQuat = Quat(Vector3(1f, 0f, 0f), state.pitchRadians)
        transformOf(root).apply {
            setPosition(Vector3(0f, -0.005f, 0f))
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
        pedestalOuterRing = null
        pedestalInnerRing = null
        dynamicThreatLight = null
        threatParticleEntity = null
        ambientParticleEntity = null
        forecastArcEntity = null
        forecastOrbEntity = null
        spatialAudioBeacon = null
        nodeVisuals.clear()
        nodeBasePositions.clear()
        shieldRigs.clear()
        edgeEntities.clear()
        trafficPackets.clear()
        appliedNodeMaterials.clear()
        appliedEdgeMaterials.clear()
        lastFocalKey = null
        lastCalloutKey = null
        audioResources.values.forEach { res -> runCatching { res.close() } }
        audioResources.clear()
        audioInitialized = false
        runCatching { glowTexture?.close() }
        glowTexture = null
    }

    private fun rebuildScene(
        content: SpatialViewEntityManager,
        scenarioId: String,
        nodes: List<TopologyNode>,
        edges: List<TopologyEdge>,
    ) {
        attachedCalloutRef = null
        rootEntity?.destroy(recursively = true)
        nodeVisuals.clear()
        nodeBasePositions.clear()
        shieldRigs.clear()
        edgeEntities.clear()
        trafficPackets.clear()
        appliedNodeMaterials.clear()
        appliedEdgeMaterials.clear()
        lastFocalKey = null
        lastCalloutKey = null

        val root = Entity().apply {
            setName("cyberprism_root")
            components.set(TransformComponent())
        }
        content.addEntity(root)
        rootEntity = root
        builtScenarioId = scenarioId

        // Dual-tone studio directional lighting (key + cyan rim)
        root.addChild(Entity().apply {
            setName("cyberprism_key_light")
            components.set(TransformComponent().apply {
                setQuaternion((Quat(Vector3(1f, 0f, 0f), -0.65f) * Quat(Vector3(0f, 1f, 0f), 0.45f)).normalize())
            })
            components.set(DirectionalLightComponent(Color4(0.94f, 0.98f, 1.0f, 1.0f), 1400f))
        })

        root.addChild(Entity().apply {
            setName("cyberprism_rim_light")
            components.set(TransformComponent().apply {
                setQuaternion((Quat(Vector3(1f, 0f, 0f), 0.35f) * Quat(Vector3(0f, 1f, 0f), -2.4f)).normalize())
            })
            components.set(DirectionalLightComponent(Color4(0.24f, 0.62f, 1.0f, 1.0f), 650f))
        })

        dynamicThreatLight = Entity().apply {
            setName("dynamic_threat_light")
            components.set(TransformComponent().apply { setPosition(Vector3(0f, -0.14f, 0f)) })
            components.set(PointLightComponent(Color4(0.16f, 0.86f, 0.96f, 1.0f), 220f, 0.60f))
        }.also { root.addChild(it) }

        buildHolographicPedestal(root)
        buildParticlesAndAudio(root)

        for (node in nodes) {
            val scaledPos = Vector3(
                node.pos.x * SCENE_SCALE,
                node.pos.y * SCENE_SCALE,
                node.pos.z * SCENE_SCALE,
            )
            nodeBasePositions[node.id] = scaledPos

            val radius = 0.021f + node.criticality.coerceIn(1, 5) * 0.0028f
            val visuals = buildRoleArchitecture(node, scaledPos, radius)
            root.addChild(visuals.container)
            nodeVisuals[node.id] = visuals

            // Subtle holographic tether from lower-tier nodes to radar base disc
            if (scaledPos.y < -0.02f) {
                val dropHeight = (scaledPos.y - PEDESTAL_Y).coerceAtLeast(0.02f)
                root.addChild(
                    ModelEntity(meshTetherUnit, matDropLine).apply {
                        setName("tether:${node.id}")
                        transformOf(this).apply {
                            setPosition(Vector3(scaledPos.x, PEDESTAL_Y + dropHeight * 0.5f, scaledPos.z))
                            setScaleVector(Vector3(1f, dropHeight, 1f))
                        }
                    }
                )
            }

            // Dual counter-rotating shield rings + translucent spherical forcefield dome
            val rigGroup = Entity().apply {
                setName("shield:${node.id}")
                enabled = (node.state == NodeState.ISOLATED)
                transformOf(this).setPosition(scaledPos)
            }
            val dome = ModelEntity(meshUnitSphere, matShieldForcefield).apply {
                setName("shield_dome:${node.id}")
                transformOf(this).setScaleVector(Vector3(radius * 1.72f, radius * 1.72f, radius * 1.72f))
            }
            val ringA = ModelEntity(meshUnitShieldOuter, matShieldRing).apply {
                setName("shield_ring_a:${node.id}")
                transformOf(this).setScaleVector(Vector3(radius, radius, radius))
            }
            val ringB = ModelEntity(meshUnitShieldInner, matShieldRing).apply {
                setName("shield_ring_b:${node.id}")
                transformOf(this).setScaleVector(Vector3(radius, radius, radius))
            }
            rigGroup.addChild(dome)
            rigGroup.addChild(ringA)
            rigGroup.addChild(ringB)
            root.addChild(rigGroup)
            shieldRigs[node.id] = ShieldRig(rigGroup, ringA, ringB)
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

            val edgeEntity = ModelEntity(meshEdgeUnit, mat).apply {
                setName("edge:${edge.from}->${edge.to}")
                transformOf(this).apply {
                    setPosition(midpoint)
                    setQuaternion(quatFromUpTo(dir))
                    setScaleVector(Vector3(1f, len, 1f))
                }
            }
            root.addChild(edgeEntity)
            edgeEntities += (edge to edgeEntity)

            val threatOrbA = ModelEntity(meshThreatOrbA, matPulseThreat).apply {
                setName("pulseA:${edge.from}->${edge.to}")
                enabled = edge.activeThreat
                transformOf(this).setPosition(a)
            }
            val threatOrbB = ModelEntity(meshThreatOrbB, matPulseThreat).apply {
                setName("pulseB:${edge.from}->${edge.to}")
                enabled = edge.activeThreat
                transformOf(this).setPosition(a)
            }
            val healthyOrb = ModelEntity(meshHealthyOrb, matPulseHealthy).apply {
                setName("flow:${edge.from}->${edge.to}")
                enabled = !edge.activeThreat
                transformOf(this).setPosition(a)
            }
            root.addChild(threatOrbA)
            root.addChild(threatOrbB)
            root.addChild(healthyOrb)
            trafficPackets += TrafficPacket(edge, a, b, threatOrbA, threatOrbB, healthyOrb)
        }

        // Dynamic amber laser + warning orb for next-hop predictive interception
        forecastArcEntity = ModelEntity(meshForecastEdgeUnit, matEdgeForecast).apply {
            setName("forecast_arc")
            enabled = false
        }.also { root.addChild(it) }

        forecastOrbEntity = ModelEntity(meshForecastOrb, matPulseForecast).apply {
            setName("forecast_orb")
            enabled = false
        }.also { root.addChild(it) }

        // Flat horizontal selection ring in XZ plane
        selectionHalo = ModelEntity(meshSelectionHalo, matSelectionHalo).apply {
            setName("selection_halo")
            enabled = false
        }.also { root.addChild(it) }
    }

    private fun buildHolographicPedestal(root: Entity) {
        val disc = ModelEntity(meshPedestalDisc, matPedestalDisc).apply {
            setName("pedestal_disc")
            transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y, 0f))
        }
        root.addChild(disc)

        pedestalOuterRing = ModelEntity(meshPedestalOuter, matPedestalOuter).apply {
            setName("pedestal_outer_ring")
            transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y + 0.002f, 0f))
        }.also { root.addChild(it) }

        pedestalInnerRing = ModelEntity(meshPedestalInner, matPedestalInner).apply {
            setName("pedestal_inner_ring")
            transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y + 0.003f, 0f))
        }.also { root.addChild(it) }

        val axisX = ModelEntity(meshAxisX, matPedestalInner).apply {
            setName("pedestal_axis_x")
            transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y + 0.002f, 0f))
        }
        val axisZ = ModelEntity(meshAxisZ, matPedestalInner).apply {
            setName("pedestal_axis_z")
            transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y + 0.002f, 0f))
        }
        root.addChild(axisX)
        root.addChild(axisZ)
    }

    private fun buildRoleArchitecture(
        node: TopologyNode,
        scaledPos: Vector3,
        radius: Float,
    ): NodeVisuals {
        val container = Entity().apply {
            setName("node:${node.id}")
            transformOf(this).setPosition(scaledPos)
            components.set(
                CollisionComponent(
                    collisionShape = listOf(ShapeResource.createSphere(radius * 1.65f)),
                    physicsMaterial = physicsMat,
                )
            )
            components.set(InteractableComponent())
            components.set(HoverEffectComponent())
        }

        val initialCoreMat = materialForNode(node.state, node.role)
        var statusCore: ModelEntity
        var statusAccent: ModelEntity? = null

        when (node.role) {
            "crown_jewel", "vault" -> {
                val base = ModelEntity(meshUnitBoxBase, matChassisDark).apply {
                    transformOf(this).apply {
                        setPosition(Vector3(0f, -radius * 0.52f, 0f))
                        setScaleVector(Vector3(radius * 1.95f, radius * 0.55f, radius * 1.95f))
                    }
                }
                statusCore = ModelEntity(meshUnitBoxCore, initialCoreMat).apply {
                    transformOf(this).apply {
                        setPosition(Vector3(0f, radius * 0.18f, 0f))
                        setQuaternion(Quat(Vector3(1f, 0f, 0f), 0.7854f))
                        setScaleVector(Vector3(radius * 1.25f, radius * 1.25f, radius * 1.25f))
                    }
                }
                statusAccent = ModelEntity(meshUnitTorusAccent, initialCoreMat).apply {
                    transformOf(this).apply {
                        setPosition(Vector3(0f, -radius * 0.25f, 0f))
                        setScaleVector(Vector3(radius * 1.12f, radius * 1.12f, radius * 1.12f))
                    }
                }
                container.addChild(base)
                container.addChild(statusCore)
                container.addChild(statusAccent)
            }

            "defense", "firewall" -> {
                val tower = ModelEntity(meshUnitCylinder, matChassisDark).apply {
                    transformOf(this).setScaleVector(Vector3(radius * 0.85f, radius * 1.85f, radius * 0.85f))
                }
                statusCore = ModelEntity(meshUnitCylinder, initialCoreMat).apply {
                    transformOf(this).apply {
                        setPosition(Vector3(0f, radius * 0.52f, 0f))
                        setScaleVector(Vector3(radius * 0.96f, radius * 0.52f, radius * 0.96f))
                    }
                }
                statusAccent = ModelEntity(meshUnitTorusAccent, initialCoreMat).apply {
                    transformOf(this).apply {
                        setPosition(Vector3(0f, -radius * 0.22f, 0f))
                        setScaleVector(Vector3(radius, radius, radius))
                    }
                }
                container.addChild(tower)
                container.addChild(statusCore)
                container.addChild(statusAccent)
            }

            "identity", "control" -> {
                val monolith = ModelEntity(meshUnitBoxCore, matChassisDark).apply {
                    transformOf(this).apply {
                        setPosition(Vector3(0f, -radius * 0.18f, 0f))
                        setScaleVector(Vector3(radius * 1.45f, radius * 1.40f, radius * 1.45f))
                    }
                }
                statusCore = ModelEntity(meshUnitCone, initialCoreMat).apply {
                    transformOf(this).apply {
                        setPosition(Vector3(0f, radius * 0.95f, 0f))
                        setScaleVector(Vector3(radius * 0.88f, radius * 1.25f, radius * 0.88f))
                    }
                }
                statusAccent = ModelEntity(meshUnitTorusAccent, initialCoreMat).apply {
                    transformOf(this).apply {
                        setPosition(Vector3(0f, radius * 0.35f, 0f))
                        setScaleVector(Vector3(radius * 1.05f, radius * 1.05f, radius * 1.05f))
                    }
                }
                container.addChild(monolith)
                container.addChild(statusCore)
                container.addChild(statusAccent)
            }

            "decoy" -> {
                val topCone = ModelEntity(meshUnitCone, matChassisDark).apply {
                    transformOf(this).apply {
                        setPosition(Vector3(0f, radius * 0.55f, 0f))
                        setScaleVector(Vector3(radius * 0.9f, radius * 1.2f, radius * 0.9f))
                    }
                }
                val botCone = ModelEntity(meshUnitCone, matChassisDark).apply {
                    transformOf(this).apply {
                        setPosition(Vector3(0f, -radius * 0.55f, 0f))
                        setQuaternion(Quat(Vector3(1f, 0f, 0f), PI.toFloat()))
                        setScaleVector(Vector3(radius * 0.9f, radius * 1.2f, radius * 0.9f))
                    }
                }
                statusCore = ModelEntity(meshUnitSphere, initialCoreMat).apply {
                    transformOf(this).setScaleVector(Vector3(radius * 0.66f, radius * 0.66f, radius * 0.66f))
                }
                container.addChild(topCone)
                container.addChild(botCone)
                container.addChild(statusCore)
            }

            else -> {
                val rack = ModelEntity(meshUnitBoxCore, matChassisDark).apply {
                    transformOf(this).apply {
                        setPosition(Vector3(0f, -radius * 0.32f, 0f))
                        setScaleVector(Vector3(radius * 1.65f, radius * 0.92f, radius * 1.65f))
                    }
                }
                statusCore = ModelEntity(meshUnitSphere, initialCoreMat).apply {
                    transformOf(this).apply {
                        setPosition(Vector3(0f, radius * 0.38f, 0f))
                        setScaleVector(Vector3(radius * 0.72f, radius * 0.72f, radius * 0.72f))
                    }
                }
                statusAccent = ModelEntity(meshUnitTorusAccent, initialCoreMat).apply {
                    transformOf(this).apply {
                        setPosition(Vector3(0f, -radius * 0.08f, 0f))
                        setScaleVector(Vector3(radius * 0.94f, radius * 0.94f, radius * 0.94f))
                    }
                }
                container.addChild(rack)
                container.addChild(statusCore)
                container.addChild(statusAccent)
            }
        }

        return NodeVisuals(
            container = container,
            role = node.role,
            statusCore = statusCore,
            statusAccent = statusAccent,
        )
    }

    private fun buildParticlesAndAudio(root: Entity) {
        val tex = glowTexture ?: createGlowTexture().also { glowTexture = it }

        // 1. Native PICO GPU particle burst on active threat nodes
        runCatching {
            val threatParticles = Entity().apply {
                setName("threat_particles")
                enabled = false
                transformOf(this)
                val pc = ParticleComponent().apply {
                    isEmitting = true
                    isLoop = true
                    emitterShape = ParticleEmitterShape(type = ParticleEmitterShapeType.SPHERE)
                    birthRateFull = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.CONSTANT, 10f, 10f)
                    mainSimulation.apply {
                        maxParticleCount = 40
                        startColor = ParticleColorVaryingProperty(
                            ParticleVaryingPropertyType.RANDOM,
                            Color4(1.0f, 0.16f, 0.28f, 1.0f),
                            Color4(1.0f, 0.66f, 0.14f, 1.0f),
                        )
                        startSize = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.012f, 0.026f)
                        startSpeed = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.06f, 0.18f)
                        lifetime = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.45f, 0.95f)
                        emitSpreadingAngle = 360f
                        isMotionEnabled = true
                        acceleration = Vector3(0f, 0.20f, 0f)
                        isColorGradientEnabled = true
                        colorGradient = ParticleColorGradient(
                            startColor = Color4(1.0f, 0.45f, 0.25f, 0.95f),
                            endColor = Color4(1.0f, 0.10f, 0.22f, 0.0f),
                        )
                        particleType = ParticleType.BILLBOARD
                        facingMode = ParticleFacingMode.CAMERA_POSITION
                        material.apply {
                            blendingMode = ParticleBlendingMode.ADDITIVE
                            baseColorMap = tex
                        }
                    }
                }
                components.set(pc)
            }
            root.addChild(threatParticles)
            threatParticleEntity = threatParticles
        }

        // 2. Subtle ambient hologram motes rising off the radar table
        runCatching {
            val ambient = Entity().apply {
                setName("hologram_ambient_particles")
                transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y + 0.01f, 0f))
                val pc = ParticleComponent().apply {
                    isEmitting = true
                    isLoop = true
                    emitterShape = ParticleEmitterShape(type = ParticleEmitterShapeType.CYLINDER)
                    birthRateFull = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.CONSTANT, 4f, 4f)
                    mainSimulation.apply {
                        maxParticleCount = 24
                        startColor = ParticleColorVaryingProperty(
                            ParticleVaryingPropertyType.RANDOM,
                            Color4(0.12f, 0.85f, 0.98f, 0.55f),
                            Color4(0.25f, 0.56f, 1.0f, 0.55f),
                        )
                        startSize = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.008f, 0.016f)
                        startSpeed = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.04f, 0.11f)
                        lifetime = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 1.0f, 1.8f)
                        emitSpreadingAngle = 25f
                        isMotionEnabled = true
                        acceleration = Vector3(0f, 0.08f, 0f)
                        isColorGradientEnabled = true
                        colorGradient = ParticleColorGradient(
                            startColor = Color4(0.20f, 0.90f, 1.0f, 0.65f),
                            endColor = Color4(0.10f, 0.60f, 0.95f, 0.0f),
                        )
                        particleType = ParticleType.BILLBOARD
                        facingMode = ParticleFacingMode.CAMERA_POSITION
                        material.apply {
                            blendingMode = ParticleBlendingMode.ADDITIVE
                            baseColorMap = tex
                        }
                    }
                }
                components.set(pc)
            }
            root.addChild(ambient)
            ambientParticleEntity = ambient
        }

        // 3. Native PICO ObjectAudioComponent spatial beacon for HRTF positional telemetry
        runCatching {
            val beacon = Entity().apply {
                setName("spatial_audio_beacon")
                transformOf(this).setPosition(Vector3(0f, 0f, 0f))
                components.set(ObjectAudioComponent(volume = 0.95f))
            }
            root.addChild(beacon)
            spatialAudioBeacon = beacon
        }
    }

    suspend fun preloadAudioResources() {
        if (audioInitialized) return
        audioInitialized = true
        val cueMap = mapOf(
            "PING_PERIMETER" to "asset://Audio/ping_perimeter.wav",
            "BREACH_PULSE" to "asset://Audio/breach_pulse.wav",
            "IDENTITY_WARN" to "asset://Audio/identity_warn.wav",
            "CRITICAL_SIREN" to "asset://Audio/critical_siren.wav",
            "SHIELD_LOCK" to "asset://Audio/shield_lock.wav",
            "DECOY_CAPTURE" to "asset://Audio/decoy_capture.wav",
            "VAULT_SEAL" to "asset://Audio/vault_seal.wav",
        )
        withContext(Dispatchers.IO) {
            cueMap.forEach { (cueName, assetPath) ->
                runCatching {
                    AudioResource.load(cueName, assetPath, LoadType.FROM_ASSETS)
                }.getOrNull()?.let { res ->
                    if (res.valid) {
                        runCatching { res.toGlobal() }
                        audioResources[cueName] = res
                    }
                }
            }
        }
    }

    private fun playSpatialAudioCue(cueType: String, x: Float, y: Float, z: Float) {
        val now = System.currentTimeMillis()
        if (now - lastAudioPlayTimeMs < 300L) return
        val beacon = spatialAudioBeacon ?: return
        if (!beacon.valid) return
        val res = audioResources[cueType] ?: audioResources["PING_PERIMETER"] ?: return
        if (!res.valid) return
        lastAudioPlayTimeMs = now
        runCatching {
            transformOf(beacon).setPosition(Vector3(x * SCENE_SCALE, y * SCENE_SCALE, z * SCENE_SCALE))
            beacon.playAudio(res)
        }
    }

    private fun createGlowTexture(): TextureResource {
        val size = 64
        val cx = size / 2f
        val cy = size / 2f
        val maxDist = cx
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (py in 0 until size) {
            for (px in 0 until size) {
                val dx = px - cx
                val dy = py - cy
                val dist = sqrt(dx * dx + dy * dy)
                val norm = (1f - (dist / maxDist).coerceIn(0f, 1f))
                val alpha = (255f * norm * norm).toInt()
                bitmap.setPixel(px, py, AndroidColor.argb(alpha, 255, 255, 255))
            }
        }
        return TextureResource.create(bitmap).apply {
            runCatching { toGlobal() }
        }
    }

    private fun materialForNode(state: NodeState, role: String): Material = when (state) {
        NodeState.HEALTHY -> when (role) {
            "crown_jewel", "vault" -> matHealthyCrownGold
            "decoy" -> matHealthyDecoyViolet
            else -> matHealthyCyan
        }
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
        val cx = dir.z
        val cz = -dir.x
        val cLen = sqrt(cx * cx + cz * cz)
        if (cLen < 1e-6f) return Quat()
        val axis = Vector3(cx / cLen, 0f, cz / cLen)
        val angle = acos(dot)
        return Quat(axis, angle).normalize()
    }
}
