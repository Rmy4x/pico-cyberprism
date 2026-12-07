package com.cyberprism.spatial.ecs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Log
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
import com.pico.spatial.core.ecs.ModelFormat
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
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.PolygonFillMode
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * V2.1 spatial holographic topology engine:
 * - Sculpted multi-part .glb cyber-hardware architecture (server racks, quantum vaults, citadels, bastions, decoys)
 * - Dark-obsidian octagonal holo-table with 1024x1024 crisp HUD compass radar deck
 * - Geodesic wireframe additive energy shields (zero milky occlusion)
 * - Floating 3D HUD node nameplates with live state badges and port labels
 * - Native PICO GPU particles, dynamic point lighting, and HRTF ObjectAudioComponent
 */
class TopologySceneController {
    companion object {
        private const val TAG = "CyberPrism3D"
        private const val SCENE_SCALE = 0.192f
        private const val PEDESTAL_Y = -0.140f
        private const val ROOT_OFFSET_Y = 0.020f

        private val GLB_ASSET_NAMES = listOf(
            "holo_stage_frame.glb",
            "holo_stage_glow.glb",
            "holo_deck_quad.glb",
            "nameplate_quad.glb",
            "geodesic_cage.glb",
            "server_chassis.glb",
            "server_glow.glb",
            "vault_chassis.glb",
            "vault_glow.glb",
            "identity_chassis.glb",
            "identity_glow.glb",
            "bastion_chassis.glb",
            "bastion_glow.glb",
            "decoy_chassis.glb",
            "decoy_glow.glb",
        )
    }

    private data class NodeVisuals(
        val node: TopologyNode,
        val container: Entity,
        val role: String,
        val statusCore: ModelEntity,
        val nameplateEntity: ModelEntity?,
        val radius: Float,
    )

    private data class ShieldRig(
        val group: Entity,
        val cage: ModelEntity,
        val ringA: ModelEntity,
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
    private var builtAssetRevision: Int = -1
    private var selectionHalo: ModelEntity? = null
    private var holoDeckSurface: ModelEntity? = null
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

    private val glbMeshes = ConcurrentHashMap<String, MeshResource>()
    @Volatile private var holoDeckTexture: TextureResource? = null
    @Volatile private var assetsInitialized = false
    @Volatile private var loadedAssetRevision = 0

    private var glowTexture: TextureResource? = null
    private val audioResources = ConcurrentHashMap<String, AudioResource>()
    @Volatile private var audioInitialized = false
    private var lastPlayedAudioSeq = -1L
    private var lastAudioPlayTimeMs = 0L

    private val nameplateTextures = mutableMapOf<String, TextureResource>()
    private val nameplateMaterials = mutableMapOf<String, UnlitMaterial>()
    private val appliedNodeMaterials = mutableMapOf<String, Material>()
    private val appliedNameplateKeys = mutableMapOf<String, String>()
    private val appliedEdgeMaterials = mutableMapOf<String, Material>()
    private var lastFocalKey: String? = null
    private var lastCalloutKey: String? = null

    private val physicsMat by lazy {
        PhysicsMaterialResource().apply {
            runCatching { toGlobal() }
        }
    }

    // Fallback cached primitive meshes (zero synchronous IPC on switches)
    private val meshFallbackOuterRing by lazy { MeshResource.createTorus(outerRingRadius = 0.232f, innerRingRadius = 0.224f).apply { runCatching { toGlobal() } } }
    private val meshFallbackInnerRing by lazy { MeshResource.createTorus(outerRingRadius = 0.145f, innerRingRadius = 0.140f).apply { runCatching { toGlobal() } } }
    private val meshFallbackDisc by lazy { MeshResource.createCylinder(height = 0.002f, radius = 0.222f).apply { runCatching { toGlobal() } } }
    private val meshEdgeUnit by lazy { MeshResource.createCylinder(height = 1.0f, radius = 0.0014f).apply { runCatching { toGlobal() } } }
    private val meshThreatEdgeUnit by lazy { MeshResource.createCylinder(height = 1.0f, radius = 0.0024f).apply { runCatching { toGlobal() } } }
    private val meshForecastEdgeUnit by lazy { MeshResource.createCylinder(height = 1.0f, radius = 0.0022f).apply { runCatching { toGlobal() } } }
    private val meshTetherUnit by lazy { MeshResource.createCylinder(height = 1.0f, radius = 0.00055f).apply { runCatching { toGlobal() } } }
    private val meshAnchorPad by lazy { MeshResource.createCylinder(height = 0.0018f, radius = 0.0075f).apply { runCatching { toGlobal() } } }
    private val meshThreatOrbA by lazy { MeshResource.createSphere(radius = 0.0085f).apply { runCatching { toGlobal() } } }
    private val meshThreatOrbB by lazy { MeshResource.createSphere(radius = 0.0068f).apply { runCatching { toGlobal() } } }
    private val meshHealthyOrb by lazy { MeshResource.createSphere(radius = 0.0042f).apply { runCatching { toGlobal() } } }
    private val meshForecastOrb by lazy { MeshResource.createSphere(radius = 0.0095f).apply { runCatching { toGlobal() } } }
    private val meshSelectionHalo by lazy { MeshResource.createTorus(outerRingRadius = 0.044f, innerRingRadius = 0.039f).apply { runCatching { toGlobal() } } }
    private val meshUnitSphere by lazy { MeshResource.createSphere(radius = 1.0f).apply { runCatching { toGlobal() } } }
    private val meshUnitBoxBase by lazy { MeshResource.createBox(Vector3(1.0f, 1.0f, 1.0f), 0.14f).apply { runCatching { toGlobal() } } }
    private val meshUnitShieldOrbital by lazy { MeshResource.createTorus(outerRingRadius = 1.48f, innerRingRadius = 1.43f).apply { runCatching { toGlobal() } } }

    // Sculpted obsidian metallic hardware materials
    private val matChassisObsidian by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.055f, 0.088f, 0.148f, 1.0f))
            setEmissiveColor(Color4(0.006f, 0.014f, 0.028f, 1.0f))
            setMetallic(0.88f)
            setRoughness(0.22f)
            toGlobal()
        }
    }

    private val matStageObsidian by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.045f, 0.072f, 0.125f, 1.0f))
            setEmissiveColor(Color4(0.004f, 0.010f, 0.022f, 1.0f))
            setMetallic(0.90f)
            setRoughness(0.20f)
            toGlobal()
        }
    }

    private val matStageTrimGlow by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(0.08f, 0.82f, 0.98f, 1.0f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matHoloDeckSurface by lazy {
        UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(1.0f, 1.0f, 1.0f, 1.0f))
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            holoDeckTexture?.let { setBaseColorTexture(it) }
            toGlobal()
        }
    }

    private val matStageFallbackDark by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.02f, 0.05f, 0.10f, 1.0f))
            setEmissiveColor(Color4(0.01f, 0.06f, 0.12f, 1.0f))
            setOpacity(0.68f)
            setMetallic(0.35f)
            setRoughness(0.20f)
            toGlobal()
        }
    }

    // Vivid high-contrast node state glow materials
    private val matHealthyCyan by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.06f, 0.96f, 0.86f, 1.0f))
            setEmissiveColor(Color4(0.04f, 0.72f, 0.65f, 1.0f))
            setMetallic(0.28f)
            setRoughness(0.22f)
            toGlobal()
        }
    }

    private val matHealthyCrownGold by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.82f, 0.24f, 1.0f))
            setEmissiveColor(Color4(0.72f, 0.50f, 0.06f, 1.0f))
            setMetallic(0.42f)
            setRoughness(0.18f)
            toGlobal()
        }
    }

    private val matHealthyDecoyViolet by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.74f, 0.34f, 1.0f, 1.0f))
            setEmissiveColor(Color4(0.52f, 0.18f, 0.88f, 1.0f))
            setMetallic(0.30f)
            setRoughness(0.22f)
            toGlobal()
        }
    }

    private val matAlert by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.68f, 0.10f, 1.0f))
            setEmissiveColor(Color4(0.86f, 0.48f, 0.04f, 1.0f))
            setMetallic(0.22f)
            setRoughness(0.24f)
            toGlobal()
        }
    }

    private val matCompromised by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.14f, 0.28f, 1.0f))
            setEmissiveColor(Color4(1.0f, 0.10f, 0.22f, 1.0f))
            setMetallic(0.18f)
            setRoughness(0.20f)
            toGlobal()
        }
    }

    private val matIsolated by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.18f, 0.80f, 1.0f, 1.0f))
            setEmissiveColor(Color4(0.14f, 0.66f, 0.98f, 1.0f))
            setMetallic(0.32f)
            setRoughness(0.20f)
            toGlobal()
        }
    }

    // Transparent additive geodesic wireframe cage shield (zero milky soap-bubble!)
    private val matShieldGeodesicWireframe by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(0.16f, 0.88f, 1.0f, 1.0f))
            setPolygonFillMode(PolygonFillMode.LINE)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matShieldOrbitalRing by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(0.24f, 0.94f, 1.0f, 1.0f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matEdgeNormal by lazy {
        UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.20f, 0.64f, 0.86f, 1.0f))
            setOpacity(0.55f)
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matEdgeThreat by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(1.0f, 0.16f, 0.30f, 1.0f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matEdgeForecast by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(1.0f, 0.76f, 0.16f, 1.0f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matPulseThreat by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(1.0f, 0.28f, 0.22f, 1.0f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matPulseHealthy by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(0.16f, 0.94f, 0.88f, 1.0f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matPulseForecast by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(1.0f, 0.84f, 0.24f, 1.0f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matSelectionHalo by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(1.0f, 0.86f, 0.22f, 1.0f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matDropLine by lazy {
        UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.18f, 0.78f, 0.96f, 1.0f))
            setOpacity(0.30f)
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matAnchorPad by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(0.14f, 0.84f, 0.98f, 1.0f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    suspend fun preloadAssets(context: Context) {
        if (assetsInitialized) return
        assetsInitialized = true

        // 1. Load 1024x1024 HUD deck PNG & GLB entities concurrently on Dispatchers.IO
        val loadedEntities = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("Textures/holo_radar_deck.png").use { stream ->
                    BitmapFactory.decodeStream(stream)?.let { bmp ->
                        val tex = TextureResource.create(bmp).apply {
                            runCatching { toGlobal() }
                        }
                        holoDeckTexture = tex
                        matHoloDeckSurface.setBaseColorTexture(tex)
                        Log.i(TAG, "Loaded holo_radar_deck.png (${bmp.width}x${bmp.height})")
                        bmp.recycle()
                    }
                }
            }.onFailure { exc ->
                Log.w(TAG, "Failed to load holo_radar_deck.png", exc)
            }

            coroutineScope {
                GLB_ASSET_NAMES.map { name ->
                    async {
                        val entity = runCatching {
                            context.assets.open("Models/$name").use { stream ->
                                Entity.load(stream, ModelFormat.GLTF)
                            }
                        }.onFailure { exc ->
                            Log.w(TAG, "Failed to load GLB asset Models/$name", exc)
                        }.getOrNull()
                        name to entity
                    }
                }.awaitAll()
            }
        }

        // 2. Extract MeshResource from Entity.components on Main Thread (SDK requirement)
        withContext(Dispatchers.Main) {
            var loadedCount = 0
            for ((name, tempRoot) in loadedEntities) {
                if (tempRoot == null) continue
                runCatching {
                    val mesh = extractFirstMesh(tempRoot)
                    if (mesh != null) {
                        mesh.toGlobal()
                        glbMeshes[name] = mesh
                        loadedCount += 1
                    }
                }.onFailure { exc ->
                    Log.w(TAG, "Failed to extract mesh from Models/$name", exc)
                }
                runCatching { tempRoot.destroy(recursively = true) }
            }
            Log.i(TAG, "Preloaded $loadedCount/${GLB_ASSET_NAMES.size} sculpted GLB meshes")
            loadedAssetRevision += 1
        }
    }

    private fun extractFirstMesh(root: Entity): MeshResource? {
        val queue = ArrayDeque<Entity>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            current.components[ModelComponent::class.java]?.mesh?.let { return it }
            for (child in current.getChildren()) {
                queue.add(child)
            }
        }
        return null
    }

    fun sync(
        content: SpatialViewEntityManager,
        state: CyberPrismUiState,
        calloutEntity: Entity?,
        animPhase: Float = state.animPhase,
        assetRevision: Int = loadedAssetRevision,
    ) {
        val snapshot = state.snapshot ?: return
        val effectiveRev = maxOf(assetRevision, loadedAssetRevision)

        if (builtScenarioId != snapshot.scenarioId || builtAssetRevision != effectiveRev || rootEntity == null) {
            rebuildScene(content, snapshot.scenarioId, effectiveRev, snapshot.nodes, snapshot.edges)
        }

        val root = rootEntity ?: return

        // Gently rotate the inner HUD compass projection while keeping obsidian frame stationary
        holoDeckSurface?.let {
            transformOf(it).setQuaternion(Quat(Vector3(0f, 1f, 0f), animPhase * 0.08f))
        }

        val billboardYaw = Quat(Vector3(0f, 1f, 0f), -state.yawRadians)

        for (node in snapshot.nodes) {
            nodeVisuals[node.id]?.let { vis ->
                val coreMat = materialForNode(node.state, vis.role)
                if (appliedNodeMaterials[node.id] !== coreMat) {
                    appliedNodeMaterials[node.id] = coreMat
                    setEntityMaterial(vis.statusCore, coreMat)
                }

                // Update 3D floating HUD nameplate material when state changes & billboard toward viewer
                val npKey = "${node.id}:${node.state.name}"
                vis.nameplateEntity?.let { np ->
                    if (appliedNameplateKeys[node.id] != npKey) {
                        appliedNameplateKeys[node.id] = npKey
                        setEntityMaterial(np, getOrCreateNameplateMaterial(vis.node, node.state))
                    }
                    if (np.selfEnabled != state.showLabels) {
                        np.enabled = state.showLabels
                    }
                    if (state.showLabels) {
                        transformOf(np).setQuaternion(billboardYaw)
                    }
                }

                if (node.state == NodeState.COMPROMISED || node.state == NodeState.ALERT) {
                    val pulseScale = if (node.state == NodeState.COMPROMISED) {
                        1.0f + 0.13f * sin(animPhase * 6.5f)
                    } else {
                        1.0f + 0.07f * sin(animPhase * 4.2f)
                    }
                    transformOf(vis.container).setScaleVector(Vector3(pulseScale, pulseScale, pulseScale))
                } else {
                    transformOf(vis.container).setScaleVector(Vector3(1.0f, 1.0f, 1.0f))
                }

                if (vis.role == "crown_jewel" || vis.role == "vault" || vis.role == "decoy" || vis.role == "identity") {
                    val spin = Quat(Vector3(0f, 1f, 0f), animPhase * 0.72f)
                    transformOf(vis.statusCore).setQuaternion(spin)
                }
            }

            shieldRigs[node.id]?.let { rig ->
                val active = (node.state == NodeState.ISOLATED)
                if (rig.group.selfEnabled != active) {
                    rig.group.enabled = active
                }
                if (active) {
                    transformOf(rig.cage).setQuaternion(
                        Quat(Vector3(0f, 1f, 0f), animPhase * 0.45f)
                    )
                    transformOf(rig.ringA).setQuaternion(
                        (Quat(Vector3(0f, 1f, 0f), -animPhase * 1.35f) *
                            Quat(Vector3(1f, 0f, 0f), 0.42f)).normalize()
                    )
                }
            }
        }

        // Dynamic point light + GPU threat particles track active compromised/alert node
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
                        Vector3(focalThreatPos.x, focalThreatPos.y + 0.055f, focalThreatPos.z)
                    )
                    if (focalThreatNode.state == NodeState.COMPROMISED) {
                        plc.color = Color4(1.0f, 0.14f, 0.28f, 1.0f)
                        plc.intensity = 420f
                    } else {
                        plc.color = Color4(1.0f, 0.72f, 0.14f, 1.0f)
                        plc.intensity = 280f
                    }
                } else if (plc != null) {
                    transformOf(lightEnt).setPosition(Vector3(0f, -0.09f, 0f))
                    plc.color = Color4(0.14f, 0.88f, 0.98f, 1.0f)
                    plc.intensity = 240f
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

        val selectedPos = snapshot.selectedNodeId?.let { nodeBasePositions[it] }
        selectionHalo?.let { halo ->
            if (selectedPos != null) {
                if (!halo.selfEnabled) halo.enabled = true
                transformOf(halo).apply {
                    setPosition(Vector3(selectedPos.x, selectedPos.y - 0.015f, selectedPos.z))
                    val spin = Quat(Vector3(0f, 1f, 0f), animPhase * 1.9f)
                    setQuaternion(spin)
                }
            } else {
                if (halo.selfEnabled) halo.enabled = false
            }
        }

        // Offset selected_callout horizontally to the outer flank so it never obscures 3D nodes or shields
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
                    val calloutX = if (selectedPos.x >= 0f) {
                        maxOf(selectedPos.x + 0.125f, 0.255f).coerceAtMost(0.30f)
                    } else {
                        minOf(selectedPos.x - 0.125f, -0.255f).coerceAtLeast(-0.30f)
                    }
                    val calloutPos = Vector3(
                        calloutX,
                        selectedPos.y.coerceIn(-0.075f, 0.075f),
                        selectedPos.z + 0.030f,
                    )
                    transformOf(calloutEntity).apply {
                        setPosition(calloutPos)
                        setScaleVector(Vector3(0.88f, 0.88f, 0.88f))
                    }
                } else {
                    calloutEntity.enabled = false
                }
            }
        }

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
            setPosition(Vector3(0f, ROOT_OFFSET_Y, 0f))
            setQuaternion((yawQuat * pitchQuat).normalize())
            setScaleVector(Vector3(state.zoomScale, state.zoomScale, state.zoomScale))
        }
    }

    fun dispose() {
        attachedCalloutRef = null
        rootEntity?.destroy(recursively = true)
        rootEntity = null
        builtScenarioId = null
        builtAssetRevision = -1
        selectionHalo = null
        holoDeckSurface = null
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
        appliedNameplateKeys.clear()
        appliedEdgeMaterials.clear()
        lastFocalKey = null
        lastCalloutKey = null

        audioResources.values.forEach { res -> runCatching { res.close() } }
        audioResources.clear()
        audioInitialized = false

        nameplateMaterials.values.forEach { m -> runCatching { m.close() } }
        nameplateMaterials.clear()
        nameplateTextures.values.forEach { t -> runCatching { t.close() } }
        nameplateTextures.clear()

        glbMeshes.values.forEach { mesh -> runCatching { mesh.close() } }
        glbMeshes.clear()
        runCatching { holoDeckTexture?.close() }
        holoDeckTexture = null
        assetsInitialized = false

        runCatching { glowTexture?.close() }
        glowTexture = null
    }

    private fun rebuildScene(
        content: SpatialViewEntityManager,
        scenarioId: String,
        assetRevision: Int,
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
        appliedNameplateKeys.clear()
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
        builtAssetRevision = assetRevision

        // Studio cyber lighting (crisp white key + strong cyan rim for sculpted metallic chamfers)
        root.addChild(Entity().apply {
            setName("cyberprism_key_light")
            components.set(TransformComponent().apply {
                setQuaternion((Quat(Vector3(1f, 0f, 0f), -0.68f) * Quat(Vector3(0f, 1f, 0f), 0.42f)).normalize())
            })
            components.set(DirectionalLightComponent(Color4(0.95f, 0.98f, 1.0f, 1.0f), 1150f))
        })

        root.addChild(Entity().apply {
            setName("cyberprism_rim_light")
            components.set(TransformComponent().apply {
                setQuaternion((Quat(Vector3(1f, 0f, 0f), 0.35f) * Quat(Vector3(0f, 1f, 0f), -2.4f)).normalize())
            })
            components.set(DirectionalLightComponent(Color4(0.16f, 0.76f, 1.0f, 1.0f), 850f))
        })

        dynamicThreatLight = Entity().apply {
            setName("dynamic_threat_light")
            components.set(TransformComponent().apply { setPosition(Vector3(0f, -0.09f, 0f)) })
            components.set(PointLightComponent(Color4(0.14f, 0.88f, 0.98f, 1.0f), 240f, 0.65f))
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

            val radius = 0.0175f + node.criticality.coerceIn(1, 5) * 0.0020f
            val visuals = buildRoleArchitecture(node, scaledPos, radius)
            root.addChild(visuals.container)
            nodeVisuals[node.id] = visuals

            // Hairline projection tether + glowing deck landing pad
            if (scaledPos.y > PEDESTAL_Y + 0.025f) {
                val dropHeight = scaledPos.y - PEDESTAL_Y
                root.addChild(
                    ModelEntity(meshTetherUnit, matDropLine).apply {
                        setName("tether:${node.id}")
                        transformOf(this).apply {
                            setPosition(Vector3(scaledPos.x, PEDESTAL_Y + dropHeight * 0.5f, scaledPos.z))
                            setScaleVector(Vector3(1f, dropHeight, 1f))
                        }
                    }
                )
                root.addChild(
                    ModelEntity(meshAnchorPad, matAnchorPad).apply {
                        setName("pad:${node.id}")
                        transformOf(this).setPosition(Vector3(scaledPos.x, PEDESTAL_Y + 0.002f, scaledPos.z))
                    }
                )
            }

            // Crisp additive geodesic wireframe energy shield + single thin orbital ring
            val rigGroup = Entity().apply {
                setName("shield:${node.id}")
                enabled = (node.state == NodeState.ISOLATED)
                transformOf(this).setPosition(scaledPos)
            }
            val cageMesh = glbMeshes["geodesic_cage.glb"] ?: meshUnitSphere
            val cage = ModelEntity(cageMesh, matShieldGeodesicWireframe).apply {
                setName("shield_cage:${node.id}")
                transformOf(this).setScaleVector(Vector3(radius * 1.56f, radius * 1.56f, radius * 1.56f))
            }
            val ringA = ModelEntity(meshUnitShieldOrbital, matShieldOrbitalRing).apply {
                setName("shield_ring_a:${node.id}")
                transformOf(this).setScaleVector(Vector3(radius, radius, radius))
            }
            rigGroup.addChild(cage)
            rigGroup.addChild(ringA)
            root.addChild(rigGroup)
            shieldRigs[node.id] = ShieldRig(rigGroup, cage, ringA)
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
            val edgeMesh = if (edge.activeThreat) meshThreatEdgeUnit else meshEdgeUnit

            val edgeEntity = ModelEntity(edgeMesh, mat).apply {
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

        forecastArcEntity = ModelEntity(meshForecastEdgeUnit, matEdgeForecast).apply {
            setName("forecast_arc")
            enabled = false
        }.also { root.addChild(it) }

        forecastOrbEntity = ModelEntity(meshForecastOrb, matPulseForecast).apply {
            setName("forecast_orb")
            enabled = false
        }.also { root.addChild(it) }

        selectionHalo = ModelEntity(meshSelectionHalo, matSelectionHalo).apply {
            setName("selection_halo")
            enabled = false
        }.also { root.addChild(it) }
    }

    private fun buildHolographicPedestal(root: Entity) {
        val frameMesh = glbMeshes["holo_stage_frame.glb"]
        val glowMesh = glbMeshes["holo_stage_glow.glb"]
        val deckQuadMesh = glbMeshes["holo_deck_quad.glb"]
        val deckTex = holoDeckTexture

        if (frameMesh != null && deckQuadMesh != null && deckTex != null) {
            root.addChild(
                ModelEntity(frameMesh, matStageObsidian).apply {
                    setName("holo_stage_frame")
                    transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y, 0f))
                }
            )
            if (glowMesh != null) {
                root.addChild(
                    ModelEntity(glowMesh, matStageTrimGlow).apply {
                        setName("holo_stage_glow")
                        transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y, 0f))
                    }
                )
            }
            holoDeckSurface = ModelEntity(deckQuadMesh, matHoloDeckSurface).apply {
                setName("holo_deck_surface")
                transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y + 0.002f, 0f))
            }.also { root.addChild(it) }
        } else {
            // Immediate clean dark-obsidian fallback before async GLB IO finishes (~80ms)
            holoDeckSurface = ModelEntity(meshFallbackDisc, matStageFallbackDark).apply {
                setName("pedestal_fallback_disc")
                transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y, 0f))
            }.also { root.addChild(it) }
            root.addChild(
                ModelEntity(meshFallbackOuterRing, matStageTrimGlow).apply {
                    setName("pedestal_fallback_outer")
                    transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y + 0.002f, 0f))
                }
            )
            root.addChild(
                ModelEntity(meshFallbackInnerRing, matEdgeNormal).apply {
                    setName("pedestal_fallback_inner")
                    transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y + 0.003f, 0f))
                }
            )
        }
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
                    collisionShape = listOf(ShapeResource.createSphere(radius * 1.75f)),
                    physicsMaterial = physicsMat,
                )
            )
            components.set(InteractableComponent())
            components.set(HoverEffectComponent())
        }

        val initialCoreMat = materialForNode(node.state, node.role)
        val (chassisName, glowName) = when (node.role) {
            "crown_jewel", "vault" -> "vault_chassis.glb" to "vault_glow.glb"
            "identity", "control" -> "identity_chassis.glb" to "identity_glow.glb"
            "defense", "firewall" -> "bastion_chassis.glb" to "bastion_glow.glb"
            "decoy" -> "decoy_chassis.glb" to "decoy_glow.glb"
            else -> "server_chassis.glb" to "server_glow.glb"
        }

        val chassisMesh = glbMeshes[chassisName] ?: meshUnitBoxBase
        val glowMesh = glbMeshes[glowName] ?: meshUnitSphere
        val archScale = Vector3(radius * 1.15f, radius * 1.15f, radius * 1.15f)

        val chassisEntity = ModelEntity(chassisMesh, matChassisObsidian).apply {
            setName("chassis:${node.id}")
            transformOf(this).setScaleVector(archScale)
        }
        val statusCore = ModelEntity(glowMesh, initialCoreMat).apply {
            setName("core:${node.id}")
            transformOf(this).setScaleVector(archScale)
        }
        container.addChild(chassisEntity)
        container.addChild(statusCore)

        // Floating crisp 3D HUD nameplate directly above each cyber asset
        val nameplateMesh = glbMeshes["nameplate_quad.glb"]
        val nameplateEntity = if (nameplateMesh != null) {
            val initNpKey = "${node.id}:${node.state.name}"
            appliedNameplateKeys[node.id] = initNpKey
            val npMat = getOrCreateNameplateMaterial(node, node.state)
            ModelEntity(nameplateMesh, npMat).apply {
                setName("nameplate:${node.id}")
                transformOf(this).apply {
                    setPosition(Vector3(0f, radius * 2.05f, 0f))
                    setScaleVector(Vector3(0.086f, 0.086f, 1.0f))
                }
            }.also { container.addChild(it) }
        } else {
            null
        }

        return NodeVisuals(
            node = node,
            container = container,
            role = node.role,
            statusCore = statusCore,
            nameplateEntity = nameplateEntity,
            radius = radius,
        )
    }

    private fun getOrCreateNameplateMaterial(node: TopologyNode, state: NodeState): UnlitMaterial {
        val key = "${node.id}:${state.name}"
        nameplateMaterials[key]?.let { return it }

        val w = 320
        val h = 92
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(AndroidColor.TRANSPARENT)

        val accentColor = when (state) {
            NodeState.HEALTHY -> when (node.role) {
                "crown_jewel", "vault" -> 0xFFFFCA28.toInt()
                "decoy" -> 0xFFC084FC.toInt()
                else -> 0xFF22D3EE.toInt()
            }
            NodeState.ALERT -> 0xFFFFB020.toInt()
            NodeState.COMPROMISED -> 0xFFFF3B5C.toInt()
            NodeState.ISOLATED -> 0xFF38BDF8.toInt()
        }

        val stateBadgeText = when (state) {
            NodeState.HEALTHY -> "OK"
            NodeState.ALERT -> "WARN"
            NodeState.COMPROMISED -> "CRIT"
            NodeState.ISOLATED -> "SHIELD"
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xEE040914.toInt()
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.STROKE
            strokeWidth = 3.2f
        }
        val rect = RectF(4f, 4f, w - 4f, h - 4f)
        canvas.drawRoundRect(rect, 18f, 18f, bgPaint)
        canvas.drawRoundRect(rect, 18f, 18f, borderPaint)

        // Left glowing status accent bar
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(12f, 16f, 20f, h - 16f), 4f, 4f, barPaint)

        // Node name (bold crisp white)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textSize = 27f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val clippedTitle = if (node.label.length > 15) node.label.take(14) + "…" else node.label
        canvas.drawText(clippedTitle, 32f, 41f, titlePaint)

        // Subtitle: port + state tag
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            textSize = 19f
            typeface = Typeface.MONOSPACE
        }
        val subLine = if (node.servicePort.isNotBlank()) "${node.servicePort} · $stateBadgeText" else "${node.role} · $stateBadgeText"
        canvas.drawText(subLine, 32f, 70f, subPaint)

        val tex = TextureResource.create(bmp).apply {
            runCatching { toGlobal() }
        }
        bmp.recycle()
        nameplateTextures[key] = tex

        val mat = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(1f, 1f, 1f, 1f))
            setBaseColorTexture(tex)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            toGlobal()
        }
        nameplateMaterials[key] = mat
        return mat
    }

    private fun buildParticlesAndAudio(root: Entity) {
        val tex = glowTexture ?: createGlowTexture().also { glowTexture = it }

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
                            Color4(1.0f, 0.14f, 0.26f, 1.0f),
                            Color4(1.0f, 0.64f, 0.12f, 1.0f),
                        )
                        startSize = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.010f, 0.022f)
                        startSpeed = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.05f, 0.16f)
                        lifetime = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.45f, 0.90f)
                        emitSpreadingAngle = 360f
                        isMotionEnabled = true
                        acceleration = Vector3(0f, 0.18f, 0f)
                        isColorGradientEnabled = true
                        colorGradient = ParticleColorGradient(
                            startColor = Color4(1.0f, 0.42f, 0.22f, 0.95f),
                            endColor = Color4(1.0f, 0.10f, 0.20f, 0.0f),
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
                            Color4(0.10f, 0.86f, 0.98f, 0.50f),
                            Color4(0.22f, 0.56f, 1.0f, 0.50f),
                        )
                        startSize = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.006f, 0.013f)
                        startSpeed = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.04f, 0.10f)
                        lifetime = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.9f, 1.7f)
                        emitSpreadingAngle = 25f
                        isMotionEnabled = true
                        acceleration = Vector3(0f, 0.08f, 0f)
                        isColorGradientEnabled = true
                        colorGradient = ParticleColorGradient(
                            startColor = Color4(0.18f, 0.90f, 1.0f, 0.60f),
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
