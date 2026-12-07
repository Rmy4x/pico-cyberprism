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
import com.pico.spatial.core.ecs.animation.AnimationBindTarget
import com.pico.spatial.core.ecs.animation.EaseType
import com.pico.spatial.core.ecs.animation.RepeatMode
import com.pico.spatial.core.ecs.animation.SpatialAnimation
import com.pico.spatial.core.ecs.animation.TweenAnimation
import com.pico.spatial.core.ecs.particle.ParticleBlendingMode
import com.pico.spatial.core.ecs.particle.ParticleColorGradient
import com.pico.spatial.core.ecs.particle.ParticleColorVaryingProperty
import com.pico.spatial.core.ecs.particle.ParticleEmitterShape
import com.pico.spatial.core.ecs.particle.ParticleEmitterShapeType
import com.pico.spatial.core.ecs.particle.ParticleFacingMode
import com.pico.spatial.core.ecs.particle.ParticleFloatVaryingProperty
import com.pico.spatial.core.ecs.particle.ParticleType
import com.pico.spatial.core.ecs.particle.ParticleVaryingPropertyType
import com.pico.spatial.core.ecs.resource.AnimationResource
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import java.util.ArrayDeque
import java.util.LinkedHashMap
import java.util.Locale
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
 * V3.0 VisionOS-grade spatial digital twin scene controller:
 * - Artist-sculpted PBR hardware .glb models extracted once into globalized mesh/material trees and re-instanced per node
 * - Neutral key + sky fill + azure rim directional light rig with a dynamic threat point light
 * - Minimalist dark-frosted glass halo stage (vision_halo_floor.png) + whisper-thin bezel ring
 * - Clean state halo rings under each hardware twin + razor-thin dual orbital containment shields
 * - Selective focal-only frosted 3D HUD nameplates (compromised / alert / isolated / selected / vault)
 * - Native PICO GPU particle emitters, dynamic point lighting, and HRTF ObjectAudioComponent
 */
class TopologySceneController {
    companion object {
        private const val TAG = "CyberPrism3D"
        private const val SCENE_SCALE = 0.215f
        private const val PEDESTAL_Y = -0.136f
        private const val ROOT_OFFSET_Y = 0.068f
        private const val DECK_SPIN_PERIOD_S = 240f
        private const val TURNTABLE_PERIOD_S = 23f
        private const val SHIELD_OUTER_PERIOD_S = 11.5f
        private const val SHIELD_INNER_PERIOD_S = 8.5f
        private const val SELECTION_HALO_PERIOD_S = 6.2f
        private const val THREAT_PACKET_PERIOD_S = 1.25f
        private const val HEALTHY_PACKET_PERIOD_S = 3.25f
        private const val FORECAST_ORB_PERIOD_S = 1.7f
        private const val HACKER_HOVER_OFFSET_Y = 0.045f
        private const val HACKER_HOVER_HALF_PERIOD_S = 0.8f
        private const val HACKER_FLY_DURATION_S = 1.2f
        private const val HACKER_DRONE_SCALE = 0.0534f
        private const val MAX_POPUP_CACHE_SIZE = 8
        private val HACKER_EXIT_POS = Vector3(0f, 0.42f, -0.15f)

        private val ARTIST_GLB_NAMES = listOf(
            "server_rack.glb",
            "mainframe.glb",
            "padlock.glb",
            "scifi_terminal.glb",
            "router.glb",
            "satellite_dish.glb",
            "cyber_drone.glb",
        )

        private val QUAD_GLB_NAMES = listOf(
            "holo_deck_quad.glb",
            "nameplate_quad.glb",
        )
    }

    private data class GlbNodeSpec(
        val pos: Vector3,
        val rot: Quat,
        val scale: Vector3,
        val mesh: MeshResource?,
        val materials: Array<Material>?,
        val children: List<GlbNodeSpec>,
    )

    private data class GlbMapping(
        val assetName: String,
        val scaleFactor: Float,
        val yawOffsetDeg: Float = 0f,
    )

    private data class NodeVisuals(
        val node: TopologyNode,
        val container: Entity,
        val shakeGroup: Entity,
        val modelGroup: Entity,
        val role: String,
        val baseHaloRing: ModelEntity,
        val nameplateEntity: ModelEntity?,
        val radius: Float,
        val baseYawRad: Float,
    )

    private data class ShieldRig(
        val group: Entity,
        val outerOrbital: ModelEntity,
        val innerOrbital: ModelEntity,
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
    private var stageBezelEntity: ModelEntity? = null
    private var dynamicThreatLight: Entity? = null
    private var threatParticleEntity: Entity? = null
    private var blockBurstParticleEntity: Entity? = null
    private var ambientParticleEntity: Entity? = null
    private var forecastArcEntity: ModelEntity? = null
    private var forecastOrbEntity: ModelEntity? = null
    private var spatialAudioBeacon: Entity? = null
    private var attachedCalloutRef: Entity? = null

    private var hackerAvatarParent: Entity? = null
    private var hackerAvatarHover: Entity? = null
    private var hackerAvatarNameplate: ModelEntity? = null
    private var hackerEntryPos: Vector3? = null
    private var hackerAvatarPos: Vector3? = null
    private var lastOutcomeCount: Int = 0
    private var lastHadReport: Boolean = false
    private var floatingPopupEntity: ModelEntity? = null

    private val nodeVisuals = mutableMapOf<String, NodeVisuals>()
    private val nodeBasePositions = mutableMapOf<String, Vector3>()
    private val shieldRigs = mutableMapOf<String, ShieldRig>()
    private val edgeEntities = mutableListOf<Pair<TopologyEdge, ModelEntity>>()
    private val trafficPackets = mutableListOf<TrafficPacket>()

    private val glbTrees = ConcurrentHashMap<String, GlbNodeSpec>()
    private val quadMeshes = ConcurrentHashMap<String, MeshResource>()
    private var totalGlbParts = 0
    @Volatile private var visionFloorTexture: TextureResource? = null
    @Volatile private var assetsInitialized = false
    @Volatile private var loadedAssetRevision = 0

    private var glowTexture: TextureResource? = null
    private val audioResources = ConcurrentHashMap<String, AudioResource>()
    @Volatile private var audioInitialized = false
    private var lastPlayedAudioSeq = -1L
    private var lastAudioPlayTimeMs = 0L

    private val nameplateTextures = mutableMapOf<String, TextureResource>()
    private val nameplateMaterials = mutableMapOf<String, UnlitMaterial>()
    private val popupCache = object : LinkedHashMap<String, Pair<TextureResource, UnlitMaterial>>(
        MAX_POPUP_CACHE_SIZE + 1,
        0.75f,
        true,
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, Pair<TextureResource, UnlitMaterial>>,
        ): Boolean {
            if (size > MAX_POPUP_CACHE_SIZE) {
                runCatching { eldest.value.second.close() }
                runCatching { eldest.value.first.close() }
                return true
            }
            return false
        }
    }
    private val appliedRingMaterials = mutableMapOf<String, Material>()
    private val appliedNameplateKeys = mutableMapOf<String, String>()
    private val appliedEdgeMaterials = mutableMapOf<String, Material>()
    private var lastFocalKey: String? = null
    private var lastCalloutKey: String? = null
    private val pulsingNodes = mutableMapOf<String, NodeState>()
    private val animationResources = HashMap<String, AnimationResource>()
    private var lastForecastKey: String? = null
    private var lastSelectionKey: String? = null
    private var lastBillboardYaw = Float.NaN
    private var lastRootPose: Triple<Float, Float, Float>? = null

    private val physicsMat by lazy {
        PhysicsMaterialResource().apply {
            runCatching { toGlobal() }
        }
    }

    // Minimalist geometric primitives & fallback meshes
    private val meshStageBezelRing by lazy { MeshResource.createTorus(outerRingRadius = 0.238f, innerRingRadius = 0.236f).apply { runCatching { toGlobal() } } }
    private val meshStageInnerRing by lazy { MeshResource.createTorus(outerRingRadius = 0.148f, innerRingRadius = 0.1465f).apply { runCatching { toGlobal() } } }
    private val meshStageFallbackDisc by lazy { MeshResource.createCylinder(height = 0.0014f, radius = 0.235f).apply { runCatching { toGlobal() } } }
    private val meshEdgeUnit by lazy { MeshResource.createCylinder(height = 1.0f, radius = 0.0012f).apply { runCatching { toGlobal() } } }
    private val meshThreatEdgeUnit by lazy { MeshResource.createCylinder(height = 1.0f, radius = 0.0021f).apply { runCatching { toGlobal() } } }
    private val meshForecastEdgeUnit by lazy { MeshResource.createCylinder(height = 1.0f, radius = 0.0019f).apply { runCatching { toGlobal() } } }
    private val meshTetherUnit by lazy { MeshResource.createCylinder(height = 1.0f, radius = 0.00045f).apply { runCatching { toGlobal() } } }
    private val meshAnchorPad by lazy { MeshResource.createTorus(outerRingRadius = 0.0068f, innerRingRadius = 0.0052f).apply { runCatching { toGlobal() } } }
    private val meshThreatOrbA by lazy { MeshResource.createSphere(radius = 0.0075f).apply { runCatching { toGlobal() } } }
    private val meshThreatOrbB by lazy { MeshResource.createSphere(radius = 0.0058f).apply { runCatching { toGlobal() } } }
    private val meshHealthyOrb by lazy { MeshResource.createSphere(radius = 0.0036f).apply { runCatching { toGlobal() } } }
    private val meshForecastOrb by lazy { MeshResource.createSphere(radius = 0.0085f).apply { runCatching { toGlobal() } } }
    private val meshSelectionHalo by lazy { MeshResource.createTorus(outerRingRadius = 1.15f, innerRingRadius = 1.07f).apply { runCatching { toGlobal() } } }
    private val meshNodeBaseHalo by lazy { MeshResource.createTorus(outerRingRadius = 0.94f, innerRingRadius = 0.85f).apply { runCatching { toGlobal() } } }
    private val meshShieldOrbitalOuter by lazy { MeshResource.createTorus(outerRingRadius = 1.24f, innerRingRadius = 1.205f).apply { runCatching { toGlobal() } } }
    private val meshShieldOrbitalInner by lazy { MeshResource.createTorus(outerRingRadius = 1.06f, innerRingRadius = 1.028f).apply { runCatching { toGlobal() } } }
    private val meshFallbackHardware by lazy { MeshResource.createBox(Vector3(0.75f, 0.95f, 0.55f), 0.10f).apply { runCatching { toGlobal() } } }

    // VisionOS minimal dark glass stage materials
    private val matStageBezelGlow by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(0.32f, 0.78f, 0.96f, 0.65f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matStageSubtleRing by lazy {
        UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.42f, 0.62f, 0.85f, 1.0f))
            setOpacity(0.22f)
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matVisionFloorSurface by lazy {
        UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(1.0f, 1.0f, 1.0f, 1.0f))
            setOpacity(0.74f)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            visionFloorTexture?.let { setBaseColorTexture(it) }
            toGlobal()
        }
    }

    private val matStageFallbackGlass by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.03f, 0.06f, 0.11f, 1.0f))
            setEmissiveColor(Color4(0.01f, 0.03f, 0.07f, 1.0f))
            setOpacity(0.55f)
            setMetallic(0.25f)
            setRoughness(0.18f)
            toGlobal()
        }
    }

    private val matFallbackChassis by lazy {
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.16f, 0.22f, 0.30f, 1.0f))
            setMetallic(0.78f)
            setRoughness(0.28f)
            toGlobal()
        }
    }

    // Crisp under-model state base halo ring materials (non-intrusive yet legible at a glance)
    private val matRingHealthyCyan by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(0.10f, 0.88f, 0.82f, 0.85f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matRingHealthyVaultGold by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(1.0f, 0.78f, 0.22f, 0.92f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matRingHealthyDecoyViolet by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(0.72f, 0.40f, 1.0f, 0.85f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matRingAlert by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(1.0f, 0.66f, 0.12f, 1.0f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matRingCompromised by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(1.0f, 0.16f, 0.32f, 1.0f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matRingIsolated by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(0.24f, 0.82f, 1.0f, 1.0f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    // Razor-thin orbital containment shield rings (replaces wireframe cage)
    private val matShieldOrbitalOuter by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(0.28f, 0.88f, 1.0f, 0.95f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matShieldOrbitalInner by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(0.55f, 0.94f, 1.0f, 0.75f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    // Edges & packet tracers
    private val matEdgeNormal by lazy {
        UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.26f, 0.62f, 0.84f, 1.0f))
            setOpacity(0.38f)
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matEdgeThreat by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(1.0f, 0.18f, 0.32f, 0.95f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matEdgeForecast by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(1.0f, 0.76f, 0.18f, 0.90f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matPulseThreat by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(1.0f, 0.30f, 0.24f, 1.0f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matPulseHealthy by lazy {
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(0.20f, 0.92f, 0.88f, 0.88f))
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
            setBaseColor(Color4(1.0f, 0.86f, 0.28f, 1.0f))
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matDropLine by lazy {
        UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.32f, 0.72f, 0.94f, 1.0f))
            setOpacity(0.18f)
            setDepthWrite(false)
            toGlobal()
        }
    }

    private val matAnchorPad by lazy {
        UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.28f, 0.82f, 0.98f, 1.0f))
            setOpacity(0.45f)
            setDepthWrite(false)
            toGlobal()
        }
    }

    suspend fun preloadAssets(context: Context) {
        if (assetsInitialized) return
        assetsInitialized = true

        val allGlbs = ARTIST_GLB_NAMES + QUAD_GLB_NAMES

        // 1. Decode VisionOS floor texture & load all .glb hierarchies concurrently on Dispatchers.IO
        val loadedEntities = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("Textures/vision_halo_floor.png").use { stream ->
                    BitmapFactory.decodeStream(stream)?.let { bmp ->
                        val tex = TextureResource.create(bmp).apply {
                            runCatching { toGlobal() }
                        }
                        visionFloorTexture = tex
                        matVisionFloorSurface.setBaseColorTexture(tex)
                        Log.i(TAG, "Loaded vision_halo_floor.png (${bmp.width}x${bmp.height})")
                        bmp.recycle()
                    }
                }
            }.onFailure { exc ->
                Log.w(TAG, "Failed to load vision_halo_floor.png", exc)
            }

            coroutineScope {
                allGlbs.map { name ->
                    async {
                        val entity = runCatching {
                            context.assets.open("Models/$name").use { stream ->
                                Entity.load(stream, ModelFormat.GLTF)
                            }
                        }.onFailure { exc ->
                            Log.w(TAG, "Failed to load GLB Models/$name", exc)
                        }.getOrNull()
                        name to entity
                    }
                }.awaitAll()
            }
        }

        // 2. Extract globalized MeshResource + artist Material trees on Main Thread (SDK requirement)
        withContext(Dispatchers.Main) {
            var artistCount = 0
            var quadCount = 0
            for ((name, tempRoot) in loadedEntities) {
                if (tempRoot == null) continue
                if (name in ARTIST_GLB_NAMES) {
                    runCatching {
                        val tree = extractGlbTree(tempRoot)
                        glbTrees[name] = tree
                        artistCount += 1
                    }.onFailure { exc ->
                        Log.w(TAG, "Failed to extract PBR tree from Models/$name", exc)
                    }
                    runCatching { tempRoot.destroy(recursively = true) }
                } else {
                    runCatching {
                        val mesh = extractFirstMesh(tempRoot)
                        if (mesh != null) {
                            mesh.toGlobal()
                            quadMeshes[name] = mesh
                            quadCount += 1
                        }
                    }.onFailure { exc ->
                        Log.w(TAG, "Failed to extract quad mesh from Models/$name", exc)
                    }
                    runCatching { tempRoot.destroy(recursively = true) }
                }
            }
            Log.i(TAG, "Preloaded $artistCount/${ARTIST_GLB_NAMES.size} artist PBR GLB trees & $quadCount/${QUAD_GLB_NAMES.size} HUD quads")
            loadedAssetRevision += 1
        }
    }

    private fun extractGlbTree(entity: Entity): GlbNodeSpec {
        val tc = entity.components[TransformComponent::class.java]
        val pos = tc?.position ?: Vector3(0f, 0f, 0f)
        val rot = tc?.quaternion ?: Quat()
        val scale = tc?.scaleVector ?: Vector3(1f, 1f, 1f)
        val mc = entity.components[ModelComponent::class.java]
        val mesh = mc?.mesh?.also { runCatching { it.toGlobal() } }
        val mats = mc?.materials?.let { arr ->
            val list = mutableListOf<Material>()
            for (i in 0 until arr.size) {
                arr[i]?.let { m ->
                    runCatching { m.toGlobal() }
                    list.add(m)
                }
            }
            if (list.isNotEmpty()) list.toTypedArray() else null
        }
        val childSpecs = entity.getChildren().map { extractGlbTree(it) }
        return GlbNodeSpec(pos, rot, scale, mesh, mats, childSpecs)
    }

    private fun instantiateGlbTree(spec: GlbNodeSpec, namePrefix: String, counter: IntArray): Entity {
        val ent = if (spec.mesh != null) {
            val mats: Array<Material> = spec.materials ?: arrayOf<Material>(matFallbackChassis)
            counter[0] += 1
            totalGlbParts += 1
            ModelEntity(spec.mesh, mats)
        } else {
            Entity()
        }
        ent.setName("$namePrefix#${counter[0]}")
        transformOf(ent).apply {
            setPosition(spec.pos)
            setQuaternion(spec.rot)
            setScaleVector(spec.scale)
        }
        for (child in spec.children) {
            ent.addChild(instantiateGlbTree(child, namePrefix, counter))
        }
        return ent
    }

    private fun closeGlbTreeResources(spec: GlbNodeSpec) {
        runCatching { spec.mesh?.close() }
        spec.materials?.forEach { m -> runCatching { m.close() } }
        spec.children.forEach { closeGlbTreeResources(it) }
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
            val firstSource = state.activeScenario?.incidentSteps?.minByOrNull { it.step }?.sourceId
                ?: snapshot.nodes.firstOrNull()?.id
            rebuildScene(content, snapshot.scenarioId, effectiveRev, snapshot.nodes, snapshot.edges, state.expertMode, firstSource, snapshot.stepOutcomes)
        }

        val root = rootEntity ?: return

        val billboardYaw = Quat(Vector3(0f, 1f, 0f), -state.yawRadians)
        val yawChanged = lastBillboardYaw != state.yawRadians
        lastBillboardYaw = state.yawRadians

        for (node in snapshot.nodes) {
            nodeVisuals[node.id]?.let { vis ->
                val ringMat = ringMaterialForNode(node.state, vis.role)
                if (appliedRingMaterials[node.id] !== ringMat) {
                    appliedRingMaterials[node.id] = ringMat
                    setEntityMaterial(vis.baseHaloRing, ringMat)
                }

                // Selective VisionOS 3D Nameplates: shown ONLY on focal nodes (non-healthy, selected, or crown vault)
                val isSelected = (node.id == snapshot.selectedNodeId)
                val shouldShowNameplate = state.showLabels && (
                    node.state != NodeState.HEALTHY ||
                        isSelected ||
                        vis.role == "crown_jewel"
                )
                val npKey = "${node.id}:${node.state.name}:${state.expertMode}"
                vis.nameplateEntity?.let { np ->
                    if (shouldShowNameplate && appliedNameplateKeys[node.id] != npKey) {
                        appliedNameplateKeys[node.id] = npKey
                        setEntityMaterial(np, getOrCreateNameplateMaterial(vis.node, node.state, state.expertMode))
                    }
                    val justShown = shouldShowNameplate && !np.selfEnabled
                    if (np.selfEnabled != shouldShowNameplate) {
                        np.enabled = shouldShowNameplate
                    }
                    if (shouldShowNameplate && (yawChanged || justShown)) {
                        transformOf(np).setQuaternion(billboardYaw)
                    }
                }

                // Gentle breathing emphasis on compromised/alert assets without distorting PBR proportions
                val atRisk = node.state == NodeState.COMPROMISED || node.state == NodeState.ALERT
                if (atRisk && pulsingNodes[node.id] != node.state) {
                    pulsingNodes[node.id] = node.state
                    stopAnimations(vis.container)
                    transformOf(vis.container).setScaleVector(Vector3(1f, 1f, 1f))
                    if (node.state == NodeState.COMPROMISED) {
                        pulseLoop(vis.container, amplitude = 0.09f, halfPeriodSec = 0.82f)
                    } else {
                        pulseLoop(vis.container, amplitude = 0.05f, halfPeriodSec = 1.22f)
                    }
                } else if (!atRisk && pulsingNodes.remove(node.id) != null) {
                    stopAnimations(vis.container)
                    transformOf(vis.container).setScaleVector(Vector3(1f, 1f, 1f))
                }
            }

            // Razor-thin dual orbital gyro shield when isolated
            shieldRigs[node.id]?.let { rig ->
                val active = (node.state == NodeState.ISOLATED)
                if (rig.group.selfEnabled != active) {
                    rig.group.enabled = active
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
                        Vector3(focalThreatPos.x, focalThreatPos.y + 0.060f, focalThreatPos.z)
                    )
                    if (focalThreatNode.state == NodeState.COMPROMISED) {
                        plc.color = Color4(1.0f, 0.16f, 0.30f, 1.0f)
                        plc.intensity = 460f
                    } else {
                        plc.color = Color4(1.0f, 0.72f, 0.16f, 1.0f)
                        plc.intensity = 300f
                    }
                } else if (plc != null) {
                    transformOf(lightEnt).setPosition(Vector3(0f, 0.04f, 0f))
                    plc.color = Color4(0.30f, 0.82f, 1.0f, 1.0f)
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

        val forecastKey = forecastPair?.let { "${it.first}->${it.second}" }
        if (forecastKey != lastForecastKey) {
            lastForecastKey = forecastKey
            val fromPos = forecastPair?.let { nodeBasePositions[it.first] }
            val toPos = forecastPair?.let { nodeBasePositions[it.second] }
            val len = if (fromPos != null && toPos != null) distance(fromPos, toPos) else 0f
            if (fromPos != null && toPos != null && len > 1e-4f) {
                val dir = Vector3((toPos.x - fromPos.x) / len, (toPos.y - fromPos.y) / len, (toPos.z - fromPos.z) / len)
                forecastArcEntity?.let { arc ->
                    if (!arc.selfEnabled) arc.enabled = true
                    transformOf(arc).apply {
                        setPosition(midpoint(fromPos, toPos))
                        setQuaternion(quatFromUpTo(dir))
                        setScaleVector(Vector3(1f, len, 1f))
                    }
                }
                forecastOrbEntity?.let { orb ->
                    if (!orb.selfEnabled) orb.enabled = true
                    stopAnimations(orb)
                    travelLoop(orb, fromPos, toPos, FORECAST_ORB_PERIOD_S, 0f)
                }
            } else {
                forecastArcEntity?.let { if (it.selfEnabled) it.enabled = false }
                forecastOrbEntity?.let { orb ->
                    if (orb.selfEnabled) orb.enabled = false
                    stopAnimations(orb)
                }
            }
        }

        trafficPackets.forEach { pkt ->
            val isThreat = (pkt.edge.from to pkt.edge.to) in activeEdgeSet
            if (pkt.threatOrbA.selfEnabled != isThreat) pkt.threatOrbA.enabled = isThreat
            if (pkt.threatOrbB.selfEnabled != isThreat) pkt.threatOrbB.enabled = isThreat
            if (pkt.healthyOrb.selfEnabled == isThreat) pkt.healthyOrb.enabled = !isThreat
        }

        val selectedVis = snapshot.selectedNodeId?.let { nodeVisuals[it] }
        val selectedPos = snapshot.selectedNodeId?.let { nodeBasePositions[it] }
        selectionHalo?.let { halo ->
            if (selectedPos != null && selectedVis != null) {
                if (!halo.selfEnabled) halo.enabled = true
                if (lastSelectionKey != snapshot.selectedNodeId) {
                    lastSelectionKey = snapshot.selectedNodeId
                    val r = selectedVis.radius * 1.32f
                    transformOf(halo).apply {
                        setPosition(Vector3(selectedPos.x, selectedPos.y - selectedVis.radius * 0.68f, selectedPos.z))
                        setScaleVector(Vector3(r, r, r))
                    }
                }
            } else {
                lastSelectionKey = null
                if (halo.selfEnabled) halo.enabled = false
            }
        }

        // Offset selected_callout cleanly outside the hardware cluster so it never blocks 3D nodes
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
                        maxOf(selectedPos.x + 0.135f, 0.265f).coerceAtMost(0.305f)
                    } else {
                        minOf(selectedPos.x - 0.135f, -0.265f).coerceAtLeast(-0.305f)
                    }
                    val calloutPos = Vector3(
                        calloutX,
                        selectedPos.y.coerceIn(-0.065f, 0.075f),
                        selectedPos.z + 0.028f,
                    )
                    transformOf(calloutEntity).apply {
                        setPosition(calloutPos)
                        setScaleVector(Vector3(0.84f, 0.84f, 0.84f))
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

        val rootPose = Triple(state.yawRadians, state.pitchRadians, state.zoomScale)
        if (lastRootPose != rootPose) {
            lastRootPose = rootPose
            val yawQuat = Quat(Vector3(0f, 1f, 0f), state.yawRadians)
            val pitchQuat = Quat(Vector3(1f, 0f, 0f), state.pitchRadians)
            transformOf(root).apply {
                setPosition(Vector3(0f, ROOT_OFFSET_Y, 0f))
                setQuaternion((yawQuat * pitchQuat).normalize())
                setScaleVector(Vector3(state.zoomScale, state.zoomScale, state.zoomScale))
            }
        }

        // Hacker drone nameplate stays visible only in novice mode
        hackerAvatarNameplate?.let { np ->
            val showNp = state.showLabels && !state.expertMode && (hackerAvatarParent?.selfEnabled == true)
            val justShown = showNp && !np.selfEnabled
            if (np.selfEnabled != showNp) np.enabled = showNp
            if (showNp && (yawChanged || justShown)) {
                transformOf(np).setQuaternion(billboardYaw)
            }
        }

        syncStepOutcomeAnimations(snapshot, billboardYaw)
    }

    fun hideBlockBurst() {
        blockBurstParticleEntity?.let { if (it.selfEnabled) it.enabled = false }
    }

    fun hideFloatingPopup() {
        floatingPopupEntity?.let {
            if (it.selfEnabled) it.enabled = false
            stopAnimations(it)
        }
    }

    fun hideHackerAvatar() {
        hackerAvatarParent?.let {
            if (it.selfEnabled) it.enabled = false
            stopAnimations(it)
        }
    }

    fun playVictorySealAudio(spatialAudioEnabled: Boolean) {
        if (spatialAudioEnabled) {
            playSpatialAudioCue("VAULT_SEAL", 0f, 0f, 0f)
        }
    }

    private fun hoverPosForNode(nodeId: String?): Vector3? =
        nodeId?.let { nodeBasePositions[it] }?.let { Vector3(it.x, it.y + HACKER_HOVER_OFFSET_Y, it.z) }

    private fun syncStepOutcomeAnimations(
        snapshot: com.cyberprism.spatial.engine.SimulationSnapshot,
        billboardYaw: Quat,
    ) {
        val avatar = hackerAvatarParent
        val outcomes = snapshot.stepOutcomes
        val hasReport = snapshot.defenseReport != null

        // Reset simulation in the same scenario: snap hacker drone cleanly back to entry node
        if (outcomes.isEmpty() && lastOutcomeCount > 0) {
            lastOutcomeCount = 0
            lastHadReport = false
            hideBlockBurst()
            hideFloatingPopup()
            if (avatar != null) {
                stopAnimations(avatar)
                avatar.enabled = true
                val resetPos = hackerEntryPos ?: Vector3(0f, 0.16f, -0.12f)
                transformOf(avatar).setPosition(resetPos)
                hackerAvatarPos = resetPos
            }
            return
        }

        var handledReportInStep = false
        if (outcomes.size > lastOutcomeCount) {
            lastOutcomeCount = outcomes.size
            val outcome = outcomes.last()
            val from = hackerAvatarPos ?: hackerEntryPos ?: hoverPosForNode(outcome.sourceId) ?: Vector3(0f, 0.16f, -0.12f)
            val srcHover = hoverPosForNode(outcome.sourceId) ?: from
            val primaryHover = hoverPosForNode(outcome.targetId) ?: from
            val finalHover = hoverPosForNode(outcome.finalTargetId) ?: primaryHover
            val exitNow = hasReport && !lastHadReport
            if (exitNow) {
                lastHadReport = true
                handledReportInStep = true
            }

            if (!outcome.landed || outcome.rerouted) {
                val blockNodeId = outcome.blockedAtId ?: outcome.targetId
                val blockPos = nodeBasePositions[blockNodeId]
                shieldRigs[blockNodeId]?.let { playShieldRebound(it.group) }
                if (blockPos != null) {
                    blockBurstParticleEntity?.let { p ->
                        transformOf(p).setPosition(blockPos)
                        p.enabled = true
                    }
                    val popText = if (snapshot.combo >= 2 && !outcome.landed) "连击 ×${snapshot.combo}！" else "拦截！+150"
                    triggerFloatingPopup(blockPos, popText, billboardYaw)
                }
            }

            if (outcome.landed) {
                nodeVisuals[outcome.finalTargetId]?.let { playNodeShake(it.shakeGroup) }
                if (avatar != null) {
                    avatar.enabled = true
                    if (outcome.rerouted) {
                        val bouncePt = lerpVec(from, primaryHover, 0.6f)
                        val outRes = getOrCreateFlyResource(from, bouncePt, 0.50f, EaseType.EASE_OUT)
                        val rerouteRes = getOrCreateFlyResource(bouncePt, finalHover, 0.70f, EaseType.EASE_INOUT)
                        val seqList = mutableListOf(outRes, rerouteRes)
                        val seqKey = StringBuilder("reroute:${vecKey(from)}>${vecKey(bouncePt)}>${vecKey(finalHover)}")
                        if (exitNow) {
                            seqList += getOrCreateFlyResource(finalHover, HACKER_EXIT_POS, HACKER_FLY_DURATION_S, EaseType.EASE_IN)
                            seqKey.append(">exit")
                            hackerAvatarPos = HACKER_EXIT_POS
                        } else {
                            hackerAvatarPos = finalHover
                        }
                        playSequence(avatar, seqKey.toString(), seqList)
                    } else if (exitNow) {
                        val flyRes = getOrCreateFlyResource(from, finalHover, HACKER_FLY_DURATION_S, EaseType.EASE_INOUT)
                        val exitRes = getOrCreateFlyResource(finalHover, HACKER_EXIT_POS, HACKER_FLY_DURATION_S, EaseType.EASE_IN)
                        playSequence(avatar, "seq:${vecKey(from)}>${vecKey(finalHover)}>exit", listOf(flyRes, exitRes))
                        hackerAvatarPos = HACKER_EXIT_POS
                    } else {
                        flyOnce(avatar, from, finalHover, HACKER_FLY_DURATION_S, EaseType.EASE_INOUT)
                        hackerAvatarPos = finalHover
                    }
                }
            } else {
                val blockHover = hoverPosForNode(outcome.blockedAtId ?: outcome.targetId) ?: finalHover
                if (avatar != null) {
                    avatar.enabled = true
                    val bouncePt = lerpVec(from, blockHover, 0.6f)
                    val outRes = getOrCreateFlyResource(from, bouncePt, 0.55f, EaseType.EASE_OUT)
                    val backRes = getOrCreateFlyResource(bouncePt, srcHover, 0.65f, EaseType.EASE_INOUT)
                    val seqList = mutableListOf(outRes, backRes)
                    val seqKey = StringBuilder("bounce:${vecKey(from)}>${vecKey(bouncePt)}>${vecKey(srcHover)}")
                    if (exitNow) {
                        seqList += getOrCreateFlyResource(srcHover, HACKER_EXIT_POS, HACKER_FLY_DURATION_S, EaseType.EASE_IN)
                        seqKey.append(">exit")
                        hackerAvatarPos = HACKER_EXIT_POS
                    } else {
                        hackerAvatarPos = srcHover
                    }
                    playSequence(avatar, seqKey.toString(), seqList)
                }
            }
        }

        if (hasReport && !lastHadReport && !handledReportInStep) {
            lastHadReport = true
            if (avatar != null) {
                val from = hackerAvatarPos ?: hackerEntryPos ?: Vector3(0f, 0.16f, -0.12f)
                avatar.enabled = true
                flyOnce(avatar, from, HACKER_EXIT_POS, HACKER_FLY_DURATION_S, EaseType.EASE_IN)
                hackerAvatarPos = HACKER_EXIT_POS
            }
        }

        if (handledReportInStep && snapshot.defenseReport?.grade == "S") {
            stageBezelEntity?.let { playStageSPulse(it) }
        }
    }

    fun dispose() {
        attachedCalloutRef = null
        rootEntity?.destroy(recursively = true)
        releaseAnimationResources()
        rootEntity = null
        builtScenarioId = null
        builtAssetRevision = -1
        selectionHalo = null
        holoDeckSurface = null
        stageBezelEntity = null
        dynamicThreatLight = null
        threatParticleEntity = null
        blockBurstParticleEntity = null
        ambientParticleEntity = null
        forecastArcEntity = null
        forecastOrbEntity = null
        spatialAudioBeacon = null
        hackerAvatarParent = null
        hackerAvatarHover = null
        hackerAvatarNameplate = null
        hackerEntryPos = null
        hackerAvatarPos = null
        lastOutcomeCount = 0
        lastHadReport = false
        floatingPopupEntity = null
        nodeVisuals.clear()
        nodeBasePositions.clear()
        shieldRigs.clear()
        edgeEntities.clear()
        trafficPackets.clear()
        appliedRingMaterials.clear()
        appliedNameplateKeys.clear()
        appliedEdgeMaterials.clear()
        lastFocalKey = null
        lastCalloutKey = null
        pulsingNodes.clear()
        lastForecastKey = null
        lastSelectionKey = null
        lastBillboardYaw = Float.NaN
        lastRootPose = null

        audioResources.values.forEach { res -> runCatching { res.close() } }
        audioResources.clear()
        audioInitialized = false

        nameplateMaterials.values.forEach { m -> runCatching { m.close() } }
        nameplateMaterials.clear()
        nameplateTextures.values.forEach { t -> runCatching { t.close() } }
        nameplateTextures.clear()
        popupCache.values.forEach { (tex, mat) ->
            runCatching { mat.close() }
            runCatching { tex.close() }
        }
        popupCache.clear()

        glbTrees.values.forEach { tree -> closeGlbTreeResources(tree) }
        glbTrees.clear()
        quadMeshes.values.forEach { mesh -> runCatching { mesh.close() } }
        quadMeshes.clear()
        runCatching { visionFloorTexture?.close() }
        visionFloorTexture = null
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
        expertMode: Boolean,
        firstStepSourceId: String?,
        existingOutcomes: List<com.cyberprism.spatial.engine.StepOutcome>,
    ) {
        attachedCalloutRef = null
        rootEntity?.destroy(recursively = true)
        releaseAnimationResources()
        stageBezelEntity = null
        blockBurstParticleEntity = null
        hackerAvatarParent = null
        hackerAvatarHover = null
        hackerAvatarNameplate = null
        hackerEntryPos = null
        hackerAvatarPos = null
        floatingPopupEntity = null
        nodeVisuals.clear()
        nodeBasePositions.clear()
        shieldRigs.clear()
        edgeEntities.clear()
        trafficPackets.clear()
        appliedRingMaterials.clear()
        appliedNameplateKeys.clear()
        appliedEdgeMaterials.clear()
        lastFocalKey = null
        lastCalloutKey = null
        pulsingNodes.clear()
        lastForecastKey = null
        lastSelectionKey = null
        lastBillboardYaw = Float.NaN
        lastRootPose = null

        totalGlbParts = 0
        val root = Entity().apply {
            setName("cyberprism_root")
            components.set(TransformComponent())
        }
        content.addEntity(root)
        rootEntity = root
        builtScenarioId = scenarioId
        builtAssetRevision = assetRevision

        // Clean 3-point studio light rig: neutral white key + sky fill + cool azure rim
        root.addChild(Entity().apply {
            setName("cyberprism_key_light")
            components.set(TransformComponent().apply {
                setQuaternion((Quat(Vector3(1f, 0f, 0f), -0.62f) * Quat(Vector3(0f, 1f, 0f), 0.45f)).normalize())
            })
            components.set(DirectionalLightComponent(Color4(1.0f, 0.98f, 0.96f, 1.0f), 1400f))
        })

        root.addChild(Entity().apply {
            setName("cyberprism_fill_light")
            components.set(TransformComponent().apply {
                setQuaternion((Quat(Vector3(1f, 0f, 0f), -0.20f) * Quat(Vector3(0f, 1f, 0f), -0.85f)).normalize())
            })
            components.set(DirectionalLightComponent(Color4(0.55f, 0.78f, 1.0f, 1.0f), 680f))
        })

        root.addChild(Entity().apply {
            setName("cyberprism_rim_light")
            components.set(TransformComponent().apply {
                setQuaternion((Quat(Vector3(1f, 0f, 0f), 0.30f) * Quat(Vector3(0f, 1f, 0f), -2.35f)).normalize())
            })
            components.set(DirectionalLightComponent(Color4(0.28f, 0.82f, 1.0f, 1.0f), 850f))
        })

        dynamicThreatLight = Entity().apply {
            setName("dynamic_threat_light")
            components.set(TransformComponent().apply { setPosition(Vector3(0f, 0.04f, 0f)) })
            components.set(PointLightComponent(Color4(0.30f, 0.82f, 1.0f, 1.0f), 220f, 0.65f))
        }.also { root.addChild(it) }

        buildMinimalistHaloStage(root)
        holoDeckSurface?.let { spinLoopY(it, 0f, DECK_SPIN_PERIOD_S) }
        buildParticlesAndAudio(root)

        for (node in nodes) {
            val scaledPos = Vector3(
                node.pos.x * SCENE_SCALE,
                node.pos.y * SCENE_SCALE,
                node.pos.z * SCENE_SCALE,
            )
            nodeBasePositions[node.id] = scaledPos

            val radius = 0.0195f + node.criticality.coerceIn(1, 5) * 0.0022f
            val visuals = buildArtistHardwareTwin(node, scaledPos, radius, expertMode)
            root.addChild(visuals.container)
            nodeVisuals[node.id] = visuals
            if (node.role == "crown_jewel" || node.role == "decoy" || node.role == "perimeter") {
                spinLoopY(visuals.modelGroup, visuals.baseYawRad, TURNTABLE_PERIOD_S)
            }

            // Whisper-thin elevation drop line & landing ring onto the frosted glass halo floor
            if (scaledPos.y > PEDESTAL_Y + 0.028f) {
                val dropStartY = scaledPos.y - radius * 0.72f
                val dropHeight = (dropStartY - PEDESTAL_Y).coerceAtLeast(0.01f)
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
                        transformOf(this).setPosition(Vector3(scaledPos.x, PEDESTAL_Y + 0.0015f, scaledPos.z))
                    }
                )
            }

            // Razor-thin dual orbital gyro shield (keeps cloned PBR hardware 100% crisp & visible inside)
            val rigGroup = Entity().apply {
                setName("shield:${node.id}")
                enabled = (node.state == NodeState.ISOLATED)
                transformOf(this).setPosition(scaledPos)
            }
            val outerOrbital = ModelEntity(meshShieldOrbitalOuter, matShieldOrbitalOuter).apply {
                setName("shield_outer:${node.id}")
                transformOf(this).apply {
                    setQuaternion(Quat(Vector3(1f, 0f, 0f), 0.56f))
                    setScaleVector(Vector3(radius * 1.16f, radius * 1.16f, radius * 1.16f))
                }
            }
            val innerOrbital = ModelEntity(meshShieldOrbitalInner, matShieldOrbitalInner).apply {
                setName("shield_inner:${node.id}")
                transformOf(this).apply {
                    setQuaternion(Quat(Vector3(0f, 0f, 1f), -0.68f))
                    setScaleVector(Vector3(radius * 1.12f, radius * 1.12f, radius * 1.12f))
                }
            }
            val outerSpin = Entity().apply {
                setName("shield_outer_spin:${node.id}")
                transformOf(this)
                addChild(outerOrbital)
            }
            val innerSpin = Entity().apply {
                setName("shield_inner_spin:${node.id}")
                transformOf(this)
                addChild(innerOrbital)
            }
            rigGroup.addChild(outerSpin)
            rigGroup.addChild(innerSpin)
            spinLoopY(outerSpin, 0f, SHIELD_OUTER_PERIOD_S)
            spinLoopY(innerSpin, 0f, SHIELD_INNER_PERIOD_S, reverse = true)
            root.addChild(rigGroup)
            shieldRigs[node.id] = ShieldRig(rigGroup, outerOrbital, innerOrbital)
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
            val idx = trafficPackets.size - 1
            val threatOffset = (idx * 0.23f * THREAT_PACKET_PERIOD_S) % THREAT_PACKET_PERIOD_S
            travelLoop(threatOrbA, a, b, THREAT_PACKET_PERIOD_S, threatOffset)
            travelLoop(threatOrbB, a, b, THREAT_PACKET_PERIOD_S, (threatOffset + THREAT_PACKET_PERIOD_S * 0.5f) % THREAT_PACKET_PERIOD_S)
            travelLoop(healthyOrb, a, b, HEALTHY_PACKET_PERIOD_S, (idx * 0.37f * HEALTHY_PACKET_PERIOD_S) % HEALTHY_PACKET_PERIOD_S)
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
        }.also {
            root.addChild(it)
            spinLoopY(it, 0f, SELECTION_HALO_PERIOD_S)
        }

        buildHackerAvatarAndPopup(root, firstStepSourceId, existingOutcomes, expertMode)

        Log.i(TAG, "rebuildScene complete: scenario=$scenarioId rev=$assetRevision nodes=${nodeVisuals.size} glbParts=$totalGlbParts")
    }

    private fun buildHackerAvatarAndPopup(
        root: Entity,
        firstStepSourceId: String?,
        existingOutcomes: List<com.cyberprism.spatial.engine.StepOutcome>,
        expertMode: Boolean,
    ) {
        val entryHover = hoverPosForNode(firstStepSourceId) ?: Vector3(0f, 0.16f, -0.12f)
        hackerEntryPos = entryHover
        val currentTargetId = existingOutcomes.lastOrNull()?.let { if (it.landed) it.targetId else it.sourceId }
        val startHover = hoverPosForNode(currentTargetId) ?: entryHover
        hackerAvatarPos = startHover
        lastOutcomeCount = existingOutcomes.size
        lastHadReport = false

        val parent = Entity().apply {
            setName("hacker_avatar")
            transformOf(this).setPosition(startHover)
        }
        val hover = Entity().apply {
            setName("hacker_avatar_hover")
            transformOf(this).setPosition(Vector3(0f, 0f, 0f))
            components.set(PointLightComponent(Color4(1.0f, 0.14f, 0.24f, 1.0f), 120f, 0.35f))
        }
        val scaleWrap = Entity().apply {
            setName("hacker_avatar_scale")
            transformOf(this).setScaleVector(Vector3(HACKER_DRONE_SCALE, HACKER_DRONE_SCALE, HACKER_DRONE_SCALE))
        }
        val droneTree = glbTrees["cyber_drone.glb"]
        if (droneTree != null) {
            scaleWrap.addChild(instantiateGlbTree(droneTree, "pbr:hacker_avatar", intArrayOf(0)))
        } else {
            scaleWrap.addChild(
                ModelEntity(meshThreatOrbA, matPulseThreat).apply {
                    setName("fallback_hacker_avatar")
                    transformOf(this).setScaleVector(Vector3(32f, 32f, 32f))
                }
            )
        }
        hover.addChild(scaleWrap)

        val nameplateMesh = quadMeshes["nameplate_quad.glb"]
        val hackerNp = if (nameplateMesh != null) {
            val mat = getOrCreateStaticBadgeMaterial("badge:hacker_drone", "黑客", "入侵体", 0xFFFF3B5C.toInt())
            ModelEntity(nameplateMesh, mat).apply {
                setName("nameplate:hacker_avatar")
                enabled = !expertMode
                transformOf(this).apply {
                    setPosition(Vector3(0f, 0.036f, 0f))
                    setScaleVector(Vector3(0.068f, 0.068f, 1.0f))
                }
            }.also { hover.addChild(it) }
        } else {
            null
        }
        parent.addChild(hover)
        root.addChild(parent)
        hoverLoopY(hover)
        hackerAvatarParent = parent
        hackerAvatarHover = hover
        hackerAvatarNameplate = hackerNp

        if (nameplateMesh != null) {
            val initMat = getOrCreatePopupMaterial("拦截！+150")
            floatingPopupEntity = ModelEntity(nameplateMesh, initMat).apply {
                setName("floating_popup")
                enabled = false
                transformOf(this).setScaleVector(Vector3(0.072f, 0.072f, 1.0f))
            }.also { root.addChild(it) }
        }
    }

    private fun buildMinimalistHaloStage(root: Entity) {
        val deckQuadMesh = quadMeshes["holo_deck_quad.glb"]
        val deckTex = visionFloorTexture

        if (deckQuadMesh != null && deckTex != null) {
            holoDeckSurface = ModelEntity(deckQuadMesh, matVisionFloorSurface).apply {
                setName("vision_halo_floor")
                transformOf(this).apply {
                    setPosition(Vector3(0f, PEDESTAL_Y, 0f))
                    setScaleVector(Vector3(1.06f, 1.0f, 1.06f))
                }
            }.also { root.addChild(it) }
        } else {
            holoDeckSurface = ModelEntity(meshStageFallbackDisc, matStageFallbackGlass).apply {
                setName("vision_halo_fallback")
                transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y, 0f))
            }.also { root.addChild(it) }
        }

        // Single hairline architectural outer bezel + quiet inner focus ring
        stageBezelEntity = ModelEntity(meshStageBezelRing, matStageBezelGlow).apply {
            setName("vision_stage_bezel")
            transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y + 0.001f, 0f))
        }.also { root.addChild(it) }
        root.addChild(
            ModelEntity(meshStageInnerRing, matStageSubtleRing).apply {
                setName("vision_stage_inner")
                transformOf(this).setPosition(Vector3(0f, PEDESTAL_Y + 0.0015f, 0f))
            }
        )
    }

    private fun glbMappingForRole(role: String): GlbMapping = when (role) {
        "crown_jewel", "vault" -> GlbMapping("mainframe.glb", 1.86f, yawOffsetDeg = 18f)
        "identity", "control" -> GlbMapping("padlock.glb", 1.62f, yawOffsetDeg = -12f)
        "perimeter" -> GlbMapping("satellite_dish.glb", 1.72f, yawOffsetDeg = 25f)
        "iot_camera" -> GlbMapping("satellite_dish.glb", 1.20f, yawOffsetDeg = 25f)
        "defense", "gateway" -> GlbMapping("router.glb", 1.68f, yawOffsetDeg = 0f)
        "decoy" -> GlbMapping("cyber_drone.glb", 1.72f, yawOffsetDeg = 0f)
        "compute", "bastion", "telemetry" -> GlbMapping("scifi_terminal.glb", 1.68f, yawOffsetDeg = -18f)
        "iot_tv" -> GlbMapping("scifi_terminal.glb", 1.40f, yawOffsetDeg = -18f)
        "phone" -> GlbMapping("scifi_terminal.glb", 1.15f, yawOffsetDeg = -18f)
        "storage" -> GlbMapping("server_rack.glb", 1.40f, yawOffsetDeg = 14f)
        else -> GlbMapping("server_rack.glb", 1.84f, yawOffsetDeg = 14f)
    }

    private fun buildArtistHardwareTwin(
        node: TopologyNode,
        scaledPos: Vector3,
        radius: Float,
        expertMode: Boolean,
    ): NodeVisuals {
        val container = Entity().apply {
            setName("node:${node.id}")
            transformOf(this).setPosition(scaledPos)
            components.set(
                CollisionComponent(
                    collisionShape = listOf(ShapeResource.createSphere(radius * 1.70f)),
                    physicsMaterial = physicsMat,
                )
            )
            components.set(InteractableComponent())
            components.set(HoverEffectComponent())
        }

        val mapping = glbMappingForRole(node.role)
        val baseYawRad = mapping.yawOffsetDeg * (PI.toFloat() / 180f)
        val shakeGroup = Entity().apply {
            setName("shake:${node.id}")
            transformOf(this).setPosition(Vector3(0f, 0f, 0f))
        }
        container.addChild(shakeGroup)
        val modelGroup = Entity().apply {
            setName("hw_group:${node.id}")
            transformOf(this).setQuaternion(Quat(Vector3(0f, 1f, 0f), baseYawRad))
        }
        shakeGroup.addChild(modelGroup)

        val tree = glbTrees[mapping.assetName]
        val hwScale = radius * mapping.scaleFactor
        val scaleWrapper = Entity().apply {
            setName("scale:${node.id}")
            transformOf(this).setScaleVector(Vector3(hwScale, hwScale, hwScale))
        }
        modelGroup.addChild(scaleWrapper)
        if (tree != null) {
            val inst = instantiateGlbTree(tree, "pbr:${node.id}", intArrayOf(0))
            scaleWrapper.addChild(inst)
        } else {
            scaleWrapper.addChild(
                ModelEntity(meshFallbackHardware, matFallbackChassis).apply {
                    setName("fallback_hw:${node.id}")
                }
            )
        }

        // Thin glowing status base ring beneath each PBR model
        val ringMat = ringMaterialForNode(node.state, node.role)
        val baseHaloRing = ModelEntity(meshNodeBaseHalo, ringMat).apply {
            setName("ring:${node.id}")
            transformOf(this).apply {
                setPosition(Vector3(0f, -radius * 0.72f, 0f))
                setScaleVector(Vector3(radius * 1.18f, radius * 1.18f, radius * 1.18f))
            }
        }
        container.addChild(baseHaloRing)

        // Floating frosted pill nameplate (hidden unless node is Compromised / Alert / Isolated / Selected / Crown Jewel)
        val nameplateMesh = quadMeshes["nameplate_quad.glb"]
        val nameplateEntity = if (nameplateMesh != null) {
            val initNpKey = "${node.id}:${node.state.name}:$expertMode"
            appliedNameplateKeys[node.id] = initNpKey
            val npMat = getOrCreateNameplateMaterial(node, node.state, expertMode)
            ModelEntity(nameplateMesh, npMat).apply {
                setName("nameplate:${node.id}")
                transformOf(this).apply {
                    setPosition(Vector3(0f, radius * 1.65f, 0f))
                    setScaleVector(Vector3(0.082f, 0.082f, 1.0f))
                }
            }.also { container.addChild(it) }
        } else {
            null
        }

        return NodeVisuals(
            node = node,
            container = container,
            shakeGroup = shakeGroup,
            modelGroup = modelGroup,
            role = node.role,
            baseHaloRing = baseHaloRing,
            nameplateEntity = nameplateEntity,
            radius = radius,
            baseYawRad = baseYawRad,
        )
    }

    private fun ellipsizeByWidth(paint: Paint, text: String, maxWidthPx: Float): String {
        if (paint.measureText(text) <= maxWidthPx) return text
        val ellipsis = "…"
        val avail = (maxWidthPx - paint.measureText(ellipsis)).coerceAtLeast(16f)
        val count = paint.breakText(text, true, avail, null)
        return text.take(count.coerceAtLeast(1)) + ellipsis
    }

    private fun getOrCreateStaticBadgeMaterial(
        cacheKey: String,
        title: String,
        subtitle: String,
        accentColor: Int,
        monospaceSub: Boolean = false,
    ): UnlitMaterial {
        nameplateMaterials[cacheKey]?.let { return it }
        val (tex, mat) = buildPillTextureAndMaterial(title, subtitle, accentColor, monospaceSub)
        nameplateTextures[cacheKey] = tex
        nameplateMaterials[cacheKey] = mat
        return mat
    }

    private fun getOrCreatePopupMaterial(label: String): UnlitMaterial {
        popupCache[label]?.let { return it.second }
        val (tex, mat) = buildPillTextureAndMaterial(label, "零信任拦截得分", 0xFF1EE3CF.toInt(), false)
        popupCache[label] = tex to mat
        return mat
    }

    private fun getOrCreateNameplateMaterial(
        node: TopologyNode,
        state: NodeState,
        expertMode: Boolean,
    ): UnlitMaterial {
        val key = "${node.id}:${state.name}:$expertMode"
        nameplateMaterials[key]?.let { return it }

        val accentColor = when (state) {
            NodeState.HEALTHY -> when (node.role) {
                "crown_jewel", "vault" -> 0xFFFFCA28.toInt()
                "decoy" -> 0xFFC084FC.toInt()
                else -> 0xFF38BDF8.toInt()
            }
            NodeState.ALERT -> 0xFFFFB020.toInt()
            NodeState.COMPROMISED -> 0xFFFF3B5C.toInt()
            NodeState.ISOLATED -> 0xFF38BDF8.toInt()
        }
        val rawSub = if (expertMode) {
            val stateBadgeText = when (state) {
                NodeState.HEALTHY -> "SAFE"
                NodeState.ALERT -> "ALERT"
                NodeState.COMPROMISED -> "BREACH"
                NodeState.ISOLATED -> "LOCKED"
            }
            if (node.servicePort.isNotBlank()) "${node.servicePort}  ·  $stateBadgeText" else stateBadgeText
        } else {
            when (state) {
                NodeState.HEALTHY -> "安全"
                NodeState.ALERT -> "告警"
                NodeState.COMPROMISED -> "被入侵"
                NodeState.ISOLATED -> "已隔离"
            }
        }
        return getOrCreateStaticBadgeMaterial(key, node.label, rawSub, accentColor, monospaceSub = expertMode)
    }

    private fun buildPillTextureAndMaterial(
        title: String,
        subtitle: String,
        accentColor: Int,
        monospaceSub: Boolean,
    ): Pair<TextureResource, UnlitMaterial> {
        val w = 320
        val h = 76
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(AndroidColor.TRANSPARENT)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCC070D19.toInt()
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (accentColor and 0x00FFFFFF) or 0xAA000000.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2.0f
        }
        val rect = RectF(3f, 3f, w - 3f, h - 3f)
        canvas.drawRoundRect(rect, 26f, 26f, bgPaint)
        canvas.drawRoundRect(rect, 26f, 26f, borderPaint)

        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(24f, h * 0.5f, 6.5f, dotPaint)

        val maxTextWidthPx = w - 40f - 16f
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF8FAFC.toInt()
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(ellipsizeByWidth(titlePaint, title, maxTextWidthPx), 40f, 35f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            textSize = 17f
            typeface = if (monospaceSub) Typeface.MONOSPACE else Typeface.SANS_SERIF
        }
        canvas.drawText(ellipsizeByWidth(subPaint, subtitle, maxTextWidthPx), 40f, 59f, subPaint)

        val tex = TextureResource.create(bmp).apply { runCatching { toGlobal() } }
        bmp.recycle()
        val mat = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(1f, 1f, 1f, 1f))
            setBaseColorTexture(tex)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            toGlobal()
        }
        return tex to mat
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
                    birthRateFull = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.CONSTANT, 8f, 8f)
                    mainSimulation.apply {
                        maxParticleCount = 32
                        startColor = ParticleColorVaryingProperty(
                            ParticleVaryingPropertyType.RANDOM,
                            Color4(1.0f, 0.16f, 0.28f, 1.0f),
                            Color4(1.0f, 0.64f, 0.14f, 1.0f),
                        )
                        startSize = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.008f, 0.016f)
                        startSpeed = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.04f, 0.12f)
                        lifetime = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.45f, 0.85f)
                        emitSpreadingAngle = 360f
                        isMotionEnabled = true
                        acceleration = Vector3(0f, 0.14f, 0f)
                        isColorGradientEnabled = true
                        colorGradient = ParticleColorGradient(
                            startColor = Color4(1.0f, 0.42f, 0.24f, 0.88f),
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
                    birthRateFull = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.CONSTANT, 2.5f, 2.5f)
                    mainSimulation.apply {
                        maxParticleCount = 16
                        startColor = ParticleColorVaryingProperty(
                            ParticleVaryingPropertyType.RANDOM,
                            Color4(0.24f, 0.82f, 0.98f, 0.35f),
                            Color4(0.32f, 0.60f, 1.0f, 0.35f),
                        )
                        startSize = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.004f, 0.009f)
                        startSpeed = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.03f, 0.08f)
                        lifetime = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 1.0f, 1.8f)
                        emitSpreadingAngle = 20f
                        isMotionEnabled = true
                        acceleration = Vector3(0f, 0.05f, 0f)
                        isColorGradientEnabled = true
                        colorGradient = ParticleColorGradient(
                            startColor = Color4(0.26f, 0.88f, 1.0f, 0.42f),
                            endColor = Color4(0.14f, 0.62f, 0.95f, 0.0f),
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
            val burstParticles = Entity().apply {
                setName("block_burst_particles")
                enabled = false
                transformOf(this)
                val pc = ParticleComponent().apply {
                    isEmitting = true
                    isLoop = true
                    emitterShape = ParticleEmitterShape(type = ParticleEmitterShapeType.SPHERE)
                    birthRateFull = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.CONSTANT, 24f, 24f)
                    mainSimulation.apply {
                        maxParticleCount = 36
                        startColor = ParticleColorVaryingProperty(
                            ParticleVaryingPropertyType.RANDOM,
                            Color4(0.12f, 0.95f, 0.92f, 1.0f),
                            Color4(0.28f, 0.82f, 1.0f, 1.0f),
                        )
                        startSize = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.008f, 0.015f)
                        startSpeed = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.08f, 0.18f)
                        lifetime = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.30f, 0.55f)
                        emitSpreadingAngle = 360f
                        isMotionEnabled = true
                        acceleration = Vector3(0f, 0.08f, 0f)
                        isColorGradientEnabled = true
                        colorGradient = ParticleColorGradient(
                            startColor = Color4(0.18f, 0.96f, 0.94f, 0.95f),
                            endColor = Color4(0.10f, 0.72f, 1.0f, 0.0f),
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
            root.addChild(burstParticles)
            blockBurstParticleEntity = burstParticles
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

    private fun ringMaterialForNode(state: NodeState, role: String): Material = when (state) {
        NodeState.HEALTHY -> when (role) {
            "crown_jewel", "vault" -> matRingHealthyVaultGold
            "decoy" -> matRingHealthyDecoyViolet
            else -> matRingHealthyCyan
        }
        NodeState.ALERT -> matRingAlert
        NodeState.COMPROMISED -> matRingCompromised
        NodeState.ISOLATED -> matRingIsolated
    }

    private fun setEntityMaterial(entity: Entity, material: Material) {
        entity.components[ModelComponent::class.java]?.materials?.let { mats ->
            if (mats.size > 0) {
                mats[0] = material
            }
        }
    }

    private fun playLoop(entity: Entity, key: String, animation: () -> TweenAnimation) {
        runCatching {
            val resource = animationResources.getOrPut(key) {
                AnimationResource.generateWithTweenAnimation(animation())
            }
            entity.playAnimation(resource)
        }.onFailure { exc -> Log.w(TAG, "Native tween failed on ${entity.getName()}", exc) }
    }

    private fun releaseAnimationResources() {
        animationResources.values.forEach { res -> runCatching { res.close() } }
        animationResources.clear()
    }

    private fun stopAnimations(entity: Entity) {
        runCatching { entity.stopAllAnimations() }
    }

    private fun spinLoopY(entity: Entity, baseYaw: Float, periodSec: Float, reverse: Boolean = false) {
        val baseDeg = EulerAngles.radianToDegree(baseYaw)
        val sweepDeg = if (reverse) -360f else 360f
        playLoop(entity, "spin:$baseDeg:$periodSec:$reverse") {
            TweenAnimation.createTweenAnimation(
                bindTarget = AnimationBindTarget.bindEulerAngles(),
                from = EulerAngles(0f, baseDeg, 0f),
                to = EulerAngles(0f, baseDeg + sweepDeg, 0f),
                duration = periodSec,
                repeatMode = RepeatMode.RESTART,
                repeatCount = SpatialAnimation.INFINITE,
            )
        }
    }

    private fun travelLoop(entity: Entity, from: Vector3, to: Vector3, periodSec: Float, offsetSec: Float) {
        val key = "travel:${from.x},${from.y},${from.z}>${to.x},${to.y},${to.z}:$periodSec:$offsetSec"
        playLoop(entity, key) {
            TweenAnimation.createTweenAnimation(
                bindTarget = AnimationBindTarget.bindPosition(),
                from = from,
                to = to,
                duration = periodSec,
                repeatMode = RepeatMode.RESTART,
                repeatCount = SpatialAnimation.INFINITE,
                offset = offsetSec,
            )
        }
    }

    private fun pulseLoop(entity: Entity, amplitude: Float, halfPeriodSec: Float) {
        val peak = 1f + amplitude
        playLoop(entity, "pulse:$amplitude:$halfPeriodSec") {
            TweenAnimation.createTweenAnimation(
                bindTarget = AnimationBindTarget.bindScale(),
                from = Vector3(1f, 1f, 1f),
                to = Vector3(peak, peak, peak),
                duration = halfPeriodSec,
                repeatMode = RepeatMode.REVERSE,
                repeatCount = SpatialAnimation.INFINITE,
                easeType = EaseType.EASE_INOUT,
            )
        }
    }

    private fun hoverLoopY(entity: Entity) {
        playLoop(entity, "hacker_hover:$HACKER_HOVER_HALF_PERIOD_S") {
            TweenAnimation.createTweenAnimation(
                bindTarget = AnimationBindTarget.bindPosition(),
                from = Vector3(0f, -0.005f, 0f),
                to = Vector3(0f, 0.005f, 0f),
                duration = HACKER_HOVER_HALF_PERIOD_S,
                repeatMode = RepeatMode.REVERSE,
                repeatCount = SpatialAnimation.INFINITE,
                easeType = EaseType.EASE_INOUT,
            )
        }
    }

    private fun getOrCreateTweenResource(key: String, animation: () -> TweenAnimation): AnimationResource =
        animationResources.getOrPut(key) { AnimationResource.generateWithTweenAnimation(animation()) }

    private fun getOrCreateSequenceResource(key: String, steps: List<AnimationResource>): AnimationResource? =
        runCatching {
            animationResources.getOrPut(key) { AnimationResource.sequence(steps) }
        }.onFailure { exc -> Log.w(TAG, "Native tween failed building sequence $key", exc) }.getOrNull()

    private fun getOrCreateFlyResource(
        from: Vector3,
        to: Vector3,
        durationSec: Float,
        easeType: EaseType,
    ): AnimationResource {
        val key = "fly:${vecKey(from)}>${vecKey(to)}:${String.format(Locale.US, "%.2f", durationSec)}:${easeType.name}"
        return getOrCreateTweenResource(key) {
            TweenAnimation.createTweenAnimation(
                bindTarget = AnimationBindTarget.bindPosition(),
                from = from,
                to = to,
                duration = durationSec,
                repeatMode = RepeatMode.NONE,
                repeatCount = 0,
                easeType = easeType,
            )
        }
    }

    private fun flyOnce(
        entity: Entity,
        from: Vector3,
        to: Vector3,
        durationSec: Float,
        easeType: EaseType,
    ) {
        runCatching {
            val res = getOrCreateFlyResource(from, to, durationSec, easeType)
            stopAnimations(entity)
            transformOf(entity).setPosition(from)
            entity.playAnimation(res)
        }.onFailure { exc -> Log.w(TAG, "Native tween failed on ${entity.getName()}", exc) }
    }

    private fun playSequence(entity: Entity, key: String, steps: List<AnimationResource>) {
        val seq = getOrCreateSequenceResource(key, steps) ?: return
        runCatching {
            stopAnimations(entity)
            entity.playAnimation(seq)
        }.onFailure { exc -> Log.w(TAG, "Native tween failed on ${entity.getName()}", exc) }
    }

    private fun playShieldRebound(entity: Entity) {
        playLoop(entity, "shield_rebound") {
            TweenAnimation.createTweenAnimation(
                bindTarget = AnimationBindTarget.bindScale(),
                from = Vector3(1f, 1f, 1f),
                to = Vector3(1.35f, 1.35f, 1.35f),
                duration = 0.18f,
                repeatMode = RepeatMode.REVERSE,
                repeatCount = 1,
                easeType = EaseType.EASE_OUT,
            )
        }
    }

    private fun playNodeShake(entity: Entity) {
        runCatching {
            val s1 = getOrCreateTweenResource("shake_s1") {
                TweenAnimation.createTweenAnimation(
                    bindTarget = AnimationBindTarget.bindPosition(),
                    from = Vector3(0f, 0f, 0f),
                    to = Vector3(0.004f, 0f, 0f),
                    duration = 0.03f,
                    repeatMode = RepeatMode.NONE,
                    repeatCount = 0,
                    easeType = EaseType.LINEAR,
                )
            }
            val s2 = getOrCreateTweenResource("shake_s2") {
                TweenAnimation.createTweenAnimation(
                    bindTarget = AnimationBindTarget.bindPosition(),
                    from = Vector3(0.004f, 0f, 0f),
                    to = Vector3(-0.004f, 0f, 0f),
                    duration = 0.06f,
                    repeatMode = RepeatMode.REVERSE,
                    repeatCount = 2,
                    easeType = EaseType.LINEAR,
                )
            }
            val s3 = getOrCreateTweenResource("shake_s3") {
                TweenAnimation.createTweenAnimation(
                    bindTarget = AnimationBindTarget.bindPosition(),
                    from = Vector3(-0.004f, 0f, 0f),
                    to = Vector3(0f, 0f, 0f),
                    duration = 0.03f,
                    repeatMode = RepeatMode.NONE,
                    repeatCount = 0,
                    easeType = EaseType.LINEAR,
                )
            }
            val seq = getOrCreateSequenceResource("node_shake", listOf(s1, s2, s3)) ?: return
            stopAnimations(entity)
            transformOf(entity).setPosition(Vector3(0f, 0f, 0f))
            entity.playAnimation(seq)
        }.onFailure { exc -> Log.w(TAG, "Native tween failed on ${entity.getName()}", exc) }
    }

    private fun playStageSPulse(entity: Entity) {
        playLoop(entity, "stage_s_pulse") {
            TweenAnimation.createTweenAnimation(
                bindTarget = AnimationBindTarget.bindScale(),
                from = Vector3(1f, 1f, 1f),
                to = Vector3(1.07f, 1.0f, 1.07f),
                duration = 0.45f,
                repeatMode = RepeatMode.REVERSE,
                repeatCount = 1,
                easeType = EaseType.EASE_INOUT,
            )
        }
    }

    private fun triggerFloatingPopup(basePos: Vector3, label: String, billboardYaw: Quat) {
        val pop = floatingPopupEntity ?: return
        val from = Vector3(basePos.x, basePos.y + 0.032f, basePos.z)
        val to = Vector3(basePos.x, basePos.y + 0.072f, basePos.z)
        setEntityMaterial(pop, getOrCreatePopupMaterial(label))
        transformOf(pop).setQuaternion(billboardYaw)
        pop.enabled = true
        flyOnce(pop, from, to, 1.0f, EaseType.EASE_OUT)
    }

    private fun lerpVec(a: Vector3, b: Vector3, t: Float) =
        Vector3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t)

    private fun vecKey(v: Vector3): String =
        String.format(Locale.US, "%.3f,%.3f,%.3f", v.x, v.y, v.z)

    private fun distance(a: Vector3, b: Vector3): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val dz = b.z - a.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    private fun midpoint(a: Vector3, b: Vector3) = Vector3((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f, (a.z + b.z) * 0.5f)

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
