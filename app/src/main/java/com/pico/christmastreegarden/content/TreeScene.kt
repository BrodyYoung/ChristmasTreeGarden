package com.pico.christmastreegarden.content

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.max
import kotlin.math.sin

/** 音效种类，对应 assets/audio 下的 wav。 */
private enum class Sound(val file: String) {
    WATER("water.wav"),
    RUSTLE("rustle.wav"),
    BELL("bell.wav"),
    BALL("chime_ball.wav"),
    GINGERBREAD("chime_gingerbread.wav"),
    STAR("chime_star.wav"),
    CANDY("candy.wav"),
    PLANT("plant.wav"),
}

private data class Flake(var fallSpeed: Float, var drift: Float, var phase: Float)

/**
 * 圣诞树花园的 3D 场景：程序化生成整棵树的几何体，并负责每帧动画与交互结果。
 */
class TreeScene(private val context: Context, private val state: GardenState) {

    private val root = Entity()
    private val sun = Entity()
    private val garden = Entity()
    private val treeGroup = Entity()
    private val trunk = Entity()
    private val coneLow = Entity()
    private val coneMid = Entity()
    private val coneTop = Entity()
    private val sprout = Entity()
    private val seed = Entity()
    private val soil = Entity()
    private val tapper = Entity()
    private val star = Entity()
    private val elf = Entity()
    private val snowGroup = Entity()
    private val candyRoot = Entity()
    private val noteRoot = Entity()
    private val ornamentRoot = Entity()

    private val coneMaterial = pbr(0.09f, 0.29f, 0.16f, 0.85f)

    private val starMaterial = pbr(1.0f, 0.82f, 0.30f, 0.25f).apply {
        setMetallic(0.9f)
        setEmissiveColor(Color4(1f, 0.75f, 0.25f, 1f))
    }

    private val soundIds = mutableMapOf<Sound, Int>()
    private val soundPool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val flakes = mutableListOf<Pair<Entity, Flake>>()
    private val waterDrops = mutableListOf<Pair<Entity, Float>>()
    private var candies = mutableListOf<Pair<Entity, Float>>()
    private val noteEntities = mutableMapOf<String, GardenNote>()
    private val ornamentEntities = mutableMapOf<String, Entity>()

    private var scaleNow = 0.06f
    private var shakeTime = 0f
    private var snowTime = 0f
    private var candySerial = 0
    private var elfPeek = 0f
    private var tapTimes = mutableListOf<Long>()
    private var cloudTime = 0f
    private var elapsed = 0f
    private var lastNanos = 0L
    private var built = false

    private val anchors = listOf(
        Vector3(0.22f, 0.80f, -0.10f),
        Vector3(-0.20f, 0.84f, 0.08f),
        Vector3(0.13f, 0.97f, -0.14f),
        Vector3(-0.11f, 1.00f, 0.12f),
        Vector3(0.18f, 0.66f, 0.10f),
        Vector3(-0.16f, 0.64f, -0.12f),
        Vector3(0.06f, 1.10f, 0.09f),
        Vector3(-0.05f, 1.12f, -0.07f),
        Vector3(0.25f, 0.93f, 0.02f),
        Vector3(-0.24f, 0.90f, -0.02f),
    )

    // ---------------------------------------------------------------- 构建场景

    /** 一次性构建整个场景，add 由 SpatialView.initial 提供。 */
    fun build(add: (Entity) -> Unit) {
        if (built) return
        built = true

        root.setName("garden_root")
        sun.setName("garden_sun")
        sun.components.set(
            DirectionalLightComponent(Color4(1f, 0.98f, 0.93f, 1f), 1400f, false)
        )
        sun.components.get<TransformComponent>()?.eulerAngles = EulerAngles(-55f, -30f, 0f)
        root.addChild(sun)
        root.addChild(garden)

        // 花园落点在用户正前方的地面：Stage 内容原点本身就在用户眼前，
        // 这里直接用固定偏移把树放在 1.35m 前、脚下 1.45m 处。
        garden.setName("garden_anchor")
        garden.components.get<TransformComponent>()?.position = Vector3(0f, -1.45f, -1.35f)

        garden.addChild(soil)
        garden.addChild(seed)
        garden.addChild(sprout)
        garden.addChild(treeGroup)
        garden.addChild(tapper)
        garden.addChild(elf)
        garden.addChild(snowGroup)
        garden.addChild(candyRoot)
        garden.addChild(noteRoot)
        garden.addChild(ornamentRoot)

        buildSoil()
        buildSeed()
        buildSprout()
        buildTree()
        buildTapTarget()
        buildElf()
        buildSnow()
        buildSounds()

        updateStageVisibility()
        add(root)
        android.util.Log.i("GardenDemo", "build done, rootChildren=${root.getChildren().size}")
    }

    private fun buildSoil() {
        soil.setName("tap_soil")
        soil.components.set(
            ModelComponent(
                MeshResource.createSphere(0.30f),
                pbr(0.26f, 0.17f, 0.11f, 0.95f)
            )
        )
        soil.components.get<TransformComponent>()?.apply {
            position = Vector3(0f, 0.005f, 0f)
            scaleVector = Vector3(1f, 0.22f, 1f)
        }
        soil.components.set(
            CollisionComponent(
                listOf(ShapeResource.createSphere(0.30f)),
                PhysicsMaterialResource()
            )
        )
        soil.components.set(InteractableComponent())
    }

    private fun buildSeed() {
        seed.setName("seed_body")
        seed.components.set(
            ModelComponent(
                MeshResource.createSphere(0.036f),
                pbr(0.52f, 0.36f, 0.18f, 0.8f)
            )
        )
        seed.components.get<TransformComponent>()?.position = Vector3(0f, 0.055f, 0f)
    }

    private fun buildSprout() {
        sprout.setName("sprout_body")
        sprout.addChild(
            meshEntity(
                MeshResource.createCylinder(0.10f, 0.008f),
                pbr(0.30f, 0.42f, 0.16f, 0.9f),
                Vector3(0f, 0.09f, 0f)
            )
        )
        sprout.addChild(
            meshEntity(
                MeshResource.createCone(0.09f, 0.055f),
                pbr(0.16f, 0.45f, 0.20f, 0.85f),
                Vector3(0f, 0.17f, 0f)
            )
        )
    }

    private fun buildTree() {
        treeGroup.setName("tree_group")
        treeGroup.components.get<TransformComponent>()?.position = Vector3(0f, 0f, 0f)

        trunk.setName("tree_trunk")
        trunk.addChild(
            meshEntity(
                MeshResource.createCylinder(0.62f, 0.048f),
                pbr(0.34f, 0.22f, 0.13f, 0.9f),
                Vector3(0f, 0.31f, 0f)
            )
        )
        treeGroup.addChild(trunk)

        coneLow.setName("tree_cone_low")
        coneLow.addChild(
            meshEntity(
                MeshResource.createCone(0.46f, 0.32f),
                coneMaterial,
                Vector3(0f, 0.80f, 0f)
            )
        )
        treeGroup.addChild(coneLow)

        coneMid.setName("tree_cone_mid")
        coneMid.addChild(
            meshEntity(
                MeshResource.createCone(0.38f, 0.25f),
                coneMaterial,
                Vector3(0f, 0.98f, 0f)
            )
        )
        treeGroup.addChild(coneMid)

        coneTop.setName("tree_cone_top")
        coneTop.addChild(
            meshEntity(
                MeshResource.createCone(0.30f, 0.175f),
                coneMaterial,
                Vector3(0f, 1.15f, 0f)
            )
        )
        treeGroup.addChild(coneTop)

        star.setName("tree_star")
        star.components.set(ModelComponent(MeshResource.createSphere(0.062f), starMaterial))
        // 树顶星星：用一个点光源把整棵树柔和照亮。
        star.components.set(
            PointLightComponent(Color4(1f, 0.83f, 0.42f, 1f), 0f, 2.2f)
        )
        star.components.get<TransformComponent>()?.position = Vector3(0f, 1.35f, 0f)
        treeGroup.addChild(star)
    }

    private fun buildTapTarget() {
        tapper.setName("tap_tree")
        tapper.components.get<TransformComponent>()?.position = Vector3(0f, 0.82f, 0f)
        tapper.components.set(
            CollisionComponent(
                listOf(ShapeResource.createBox(Vector3(0.74f, 1.06f, 0.74f))),
                PhysicsMaterialResource()
            )
        )
        tapper.components.set(InteractableComponent())
    }

    private fun buildElf() {
        elf.setName("elf_group")
        elf.components.get<TransformComponent>()?.position = Vector3(0.02f, 0.62f, -0.16f)
        elf.addChild(
            meshEntity(
                MeshResource.createSphere(0.055f),
                pbr(0.95f, 0.72f, 0.58f, 0.6f),
                Vector3(0f, 0f, 0f)
            )
        )
        elf.addChild(
            meshEntity(
                MeshResource.createCone(0.09f, 0.05f),
                pbr(0.85f, 0.15f, 0.16f, 0.5f),
                Vector3(0f, 0.075f, 0f)
            )
        )
        elf.enabled = false
    }

    private fun buildSnow() {
        snowGroup.setName("snow_group")
        snowGroup.enabled = false
        val flakeMesh = MeshResource.createSphere(0.011f)
        val flakeMaterial = pbr(0.97f, 0.98f, 1f, 0.4f)
        repeat(FLAKE_COUNT) { index ->
            val angle = index * 2.39996f
            val radius = 0.10f + (index % 7) * 0.055f
            val entity = meshEntity(
                flakeMesh,
                flakeMaterial,
                Vector3(
                    kotlin.math.cos(angle) * radius,
                    0.15f + (index % 13) * 0.10f,
                    sin(angle) * radius
                )
            )
            entity.setName("snow_flake_$index")
            snowGroup.addChild(entity)
            flakes += entity to Flake(
                fallSpeed = 0.16f + (index % 5) * 0.03f,
                drift = 0.02f + (index % 3) * 0.01f,
                phase = index * 0.7f
            )
        }
    }

    private fun buildSounds() {
        Sound.entries.forEach { sound ->
            runCatching {
                context.assets.openFd("audio/${sound.file}").use { descriptor ->
                    soundIds[sound] = soundPool.load(descriptor, 1)
                }
            }
        }
    }

    private fun play(sound: Sound) {
        val id = soundIds[sound] ?: return
        soundPool.play(id, 1f, 1f, 1, 0, 1f)
    }

    // ------------------------------------------------------------ 用户操作入口

    /** 播下种子。 */
    fun plant() {
        if (state.stage != GrowthStage.EMPTY) return
        state.growth = 0.04f
        refreshStage()
        play(Sound.PLANT)
        state.say("种子已经放进土里，浇点水等它发芽")
    }

    /** 浇水。 */
    fun water() {
        if (state.stage == GrowthStage.EMPTY) {
            state.say("先播下种子，再浇水")
            return
        }
        if (state.stage == GrowthStage.FULL && state.growth > 0.999f) {
            state.say("圣诞树已经长成，水会顺着树枝流下来")
        }
        state.waterCount += 1
        spawnWaterDrops()
        state.growth = (state.growth + 0.16f).coerceAtMost(1f)
        refreshStage()
        play(Sound.WATER)
        state.say("浇水 ×${state.waterCount}：树又长高了一点")
    }

    /** 扫雪。 */
    fun sweep() {
        if (state.snowCover <= 0.01f) {
            state.say("树上没有积雪，可以摇一摇让它下雪")
            return
        }
        state.snowCover = 0f
        state.growth = (state.growth + 0.06f).coerceAtMost(1f)
        refreshStage()
        play(Sound.RUSTLE)
        state.say("扫掉积雪，树枝轻松了不少")
    }

    /** 选择要挂的挂件。 */
    fun selectOrnament(kind: OrnamentKind) {
        state.selectedOrnament = if (state.selectedOrnament == kind) null else kind
        state.say(
            if (state.selectedOrnament == null) "已放下挂件"
            else "拿起${kind.label}，点一下圣诞树挂上去"
        )
    }

    /** 手动跳到夜晚或白天，方便随时观察树顶星星。 */
    fun toggleDayNight() {
        dayPhase = if (state.isNight) 0.10f else 0.64f
    }

    /** 贴一张便签。 */
    fun addNote(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val id = state.notes.size + 1
        val note = GardenNote(id, trimmed)
        val anchor = anchors[(NOTE_ANCHOR_START + state.notes.size) % anchors.size]
        val entity = Entity()
        val key = "tap_note_$id"
        entity.setName(key)
        entity.components.set(
            ModelComponent(
                MeshResource.createPlane(0.13f, 0.10f, 0.008f),
                pbr(0.96f, 0.94f, 0.80f, 0.9f).apply {
                    setEmissiveColor(Color4(0.30f, 0.28f, 0.20f, 1f))
                }
            )
        )
        entity.components.get<TransformComponent>()?.apply {
            position = anchor + Vector3(0.09f, 0.02f, 0f)
            eulerAngles = EulerAngles(0f, -20f, 0f)
        }
        entity.components.set(
            CollisionComponent(
                listOf(ShapeResource.createBox(Vector3(0.14f, 0.11f, 0.04f))),
                PhysicsMaterialResource()
            )
        )
        entity.components.set(InteractableComponent())
        treeGroup.addChild(entity)
        ornamentRoot.enabled = true
        noteEntities[key] = note
        state.notes = state.notes + note
        play(Sound.BELL)
        state.say("便签贴上了树枝，点它可以再读一遍")
    }

    /** 3D 点击分发。 */
    fun onTap(entity: Entity?) {
        val target = entity ?: return
        val name = target.getName() ?: return
        when {
            name == "tap_soil" -> plant()
            name == "tap_tree" -> onTreeTap()
            name.startsWith("tap_candy_") -> collectCandy(name)
            name.startsWith("tap_note_") -> {
                noteEntities[name]?.let {
                    state.openedNote = it
                    play(Sound.BALL)
                }
            }
            else -> {
                // 挂件等子物体被点到时，也算摸到树。
                onTreeTap()
            }
        }
    }

    private fun onTreeTap() {
        if (state.stage == GrowthStage.EMPTY) {
            state.say("先把种子放到土里")
            return
        }
        if (state.stage == GrowthStage.SEED || state.stage == GrowthStage.SPROUT) {
            state.say("它还是个小苗，先多浇水")
        }
        state.selectedOrnament?.let { kind ->
            hangOrnament(kind)
            return
        }
        val now = System.currentTimeMillis()
        tapTimes = tapTimes.filter { now - it < EASTER_EGG_WINDOW }.toMutableList()
        tapTimes += now
        shake()
        if (tapTimes.size >= 3) {
            tapTimes.clear()
            dropCandies()
        }
    }

    private fun hangOrnament(kind: OrnamentKind) {
        val index = state.ornaments
        val anchor = anchors[index % anchors.size]
        val entity = Entity()
        val key = "ornament_$index"
        entity.setName(key)
        when (kind) {
            OrnamentKind.BALL ->
                entity.components.set(
                    ModelComponent(
                        MeshResource.createSphere(0.037f),
                        pbr(0.86f, 0.16f, 0.18f, 0.25f).apply { setMetallic(0.6f) }
                    )
                )
            OrnamentKind.GINGERBREAD ->
                entity.components.set(
                    ModelComponent(
                        MeshResource.createBox(Vector3(0.06f, 0.06f, 0.018f), 0.012f),
                        pbr(0.66f, 0.40f, 0.20f, 0.9f)
                    )
                )
            OrnamentKind.STAR ->
                entity.components.set(
                    ModelComponent(
                        MeshResource.createCone(0.075f, 0.045f),
                        pbr(1f, 0.85f, 0.35f, 0.3f).apply {
                            setMetallic(0.8f)
                            setEmissiveColor(Color4(1f, 0.78f, 0.30f, 1f))
                        }
                    )
                )
        }
        entity.components.get<TransformComponent>()?.apply {
            position = anchor
            eulerAngles = EulerAngles(
                if (kind == OrnamentKind.STAR) 180f else 0f,
                0f,
                0f
            )
        }
        treeGroup.addChild(entity)
        ornamentEntities[key] = entity
        state.ornaments += 1
        state.selectedOrnament = null
        state.growth = (state.growth + 0.03f).coerceAtMost(1f)
        refreshStage()
        play(
            when (kind) {
                OrnamentKind.BALL -> Sound.BALL
                OrnamentKind.GINGERBREAD -> Sound.GINGERBREAD
                OrnamentKind.STAR -> Sound.STAR
            }
        )
        state.say("挂上了${kind.label}")
    }

    private fun shake() {
        shakeTime = SHAKE_DURATION
        elfPeek = ELF_PEEK_TIME
        snowGroup.enabled = true
        snowTime = SNOW_DURATION
        state.snowCover = (state.snowCover + 0.35f).coerceAtMost(1f)
        play(Sound.BELL)
        state.say("雪花落下，铃铛响了，树后面好像有小精灵在偷看")
    }

    private fun dropCandies() {
        play(Sound.CANDY)
        repeat(CANDY_BURST) { index ->
            val entity = Entity()
            candySerial += 1
            val key = "tap_candy_$candySerial"
            entity.setName(key)
            val color = CANDY_COLORS[index % CANDY_COLORS.size]
            entity.components.set(
                ModelComponent(
                    MeshResource.createSphere(0.022f),
                    pbr(color[0], color[1], color[2], 0.35f)
                )
            )
            val angle = index * 2.39996f
            val radius = 0.12f + (index % 4) * 0.06f
            entity.components.get<TransformComponent>()?.position = Vector3(
                kotlin.math.cos(angle) * radius,
                0.55f + (index % 5) * 0.05f,
                sin(angle) * radius
            )
            entity.components.set(
                CollisionComponent(
                    listOf(ShapeResource.createSphere(0.045f)),
                    PhysicsMaterialResource()
                )
            )
            entity.components.set(InteractableComponent())
            candyRoot.addChild(entity)
            candies += entity to (0.9f + (index % 3) * 0.2f)
        }
        state.say("连摸三下，树上抖落一堆迷你糖果，弯腰捡起来吧")
    }

    private fun collectCandy(name: String) {
        val pair = candies.firstOrNull { it.first.getName() == name } ?: return
        pair.first.destroy()
        candies.remove(pair)
        state.candies += 1
        play(Sound.CANDY)
        state.say("捡到一颗糖果，一共 ${state.candies} 颗")
    }

    private fun spawnWaterDrops() {
        repeat(WATER_DROPS) { index ->
            val entity = Entity()
            entity.setName("water_drop_${elapsed.toInt()}_$index")
            entity.components.set(
                ModelComponent(
                    MeshResource.createSphere(0.014f),
                    pbr(0.45f, 0.72f, 0.95f, 0.2f)
                )
            )
            val angle = index * 2.39996f
            val radius = 0.02f + (index % 4) * 0.03f
            entity.components.get<TransformComponent>()?.position = Vector3(
                kotlin.math.cos(angle) * radius,
                1.15f + (index % 3) * 0.12f,
                sin(angle) * radius
            )
            garden.addChild(entity)
            waterDrops += entity to (1.4f + (index % 3) * 0.2f)
        }
    }

    // ---------------------------------------------------------------- 每帧更新

    fun update() {
        val now = System.nanoTime()
        val dt = if (lastNanos == 0L) 0f else
            ((now - lastNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.08f)
        lastNanos = now
        elapsed += dt

        animateGrowth(dt)
        animateTree(dt)
        animateSnow(dt)
        animateWater(dt)
        animateCandies(dt)
        animateElf(dt)
        animateTimeOfDay(dt)
        frameCount += 1
        if (frameCount == 1) syncDebug("first_frame")
    }

    private var frameCount = 0

    private fun animateGrowth(dt: Float) {
        val target = scaledGrowth(state.growth)
        scaleNow += (target - scaleNow) * (1f - kotlin.math.exp(-3.2f * dt))
        treeGroup.components.get<TransformComponent>()?.scaleVector =
            Vector3(scaleNow, scaleNow, scaleNow)
        // 小苗独立自适应缩放
        val sproutScale = 0.6f + 0.6f * (state.growth / 0.45f).coerceIn(0f, 1f)
        sprout.components.get<TransformComponent>()?.scaleVector =
            Vector3(sproutScale, sproutScale, sproutScale)
    }

    private fun animateTree(dt: Float) {
        if (shakeTime > 0f) shakeTime = max(0f, shakeTime - dt)
        val sway = sin(elapsed * 1.1f) * 1.4f
        val shake = if (shakeTime > 0f) {
            sin(elapsed * 46f) * 7.5f * (shakeTime / SHAKE_DURATION)
        } else {
            0f
        }
        treeGroup.components.get<TransformComponent>()?.eulerAngles =
            EulerAngles(0f, sway, shake)
    }

    private fun animateSnow(dt: Float) {
        if (!snowGroup.enabled) return
        snowTime -= dt
        flakes.forEach { (entity, data) ->
            val transform = entity.components.get<TransformComponent>() ?: return@forEach
            var x = transform.position.x
            var y = transform.position.y - data.fallSpeed * dt
            var z = transform.position.z
            x += sin(elapsed * 1.7f + data.phase) * data.drift * dt
            if (y < 0.04f) {
                y = 1.35f + (data.phase % 0.3f)
                x = kotlin.math.cos(data.phase * 3f) * 0.26f
                z = sin(data.phase * 3f) * 0.26f
            }
            transform.position = Vector3(x, y, z)
        }
        // 下雪时树上慢慢积雪
        cloudTime += dt
        if (cloudTime > 1.2f) {
            cloudTime = 0f
            state.snowCover = (state.snowCover + 0.03f).coerceAtMost(1f)
        }
        if (snowTime <= 0f) {
            snowGroup.enabled = false
        }
    }

    private fun animateWater(dt: Float) {
        if (waterDrops.isEmpty()) return
        val landed = mutableListOf<Pair<Entity, Float>>()
        waterDrops.forEach { (entity, speed) ->
            val transform = entity.components.get<TransformComponent>()
            if (transform == null) {
                landed += entity to speed
                return@forEach
            }
            val nextY = transform.position.y - speed * dt
            if (nextY <= 0.04f) {
                entity.destroy()
                landed += entity to speed
            } else {
                transform.position = Vector3(transform.position.x, nextY, transform.position.z)
            }
        }
        waterDrops.removeAll(landed)
    }

    private fun animateCandies(dt: Float) {
        if (candies.isEmpty()) return
        candies.forEach { (entity, speed) ->
            val transform = entity.components.get<TransformComponent>() ?: return@forEach
            val floor = 0.024f
            if (transform.position.y > floor) {
                val nextY = (transform.position.y - speed * dt).coerceAtLeast(floor)
                transform.position = Vector3(transform.position.x, nextY, transform.position.z)
            }
        }
    }

    private fun animateElf(dt: Float) {
        if (elfPeek > 0f) {
            elfPeek = max(0f, elfPeek - dt)
            val t = 1f - elfPeek / ELF_PEEK_TIME
            val lift = if (t < 0.5f) t * 2f else (1f - t) * 2f
            elf.enabled = true
            elf.components.get<TransformComponent>()?.apply {
                position = Vector3(0.02f + sin(elapsed * 3f) * 0.03f, 0.60f + lift * 0.10f, -0.16f)
                eulerAngles = EulerAngles(0f, sin(elapsed * 2.2f) * 16f, 0f)
            }
        } else if (elf.enabled) {
            elf.enabled = false
        }
    }

    private fun animateTimeOfDay(dt: Float) {
        dayPhase = (dayPhase + dt / DAY_LENGTH) % 1f
        val night = nightFactorOf(dayPhase)
        // 只在昼夜真正切换时写回共享状态，避免逐帧触发重组。
        if (state.isNight != night > 0.5f) {
            state.isNight = night > 0.5f
        }

        val light = star.components.get<PointLightComponent>()
        if (light != null) light.intensity = 60f + 1400f * night
        starMaterial.setEmissiveColor(
            Color4(1f, 0.75f, 0.25f, 0.25f + 0.75f * night)
        )
        val glow = 0.02f + 0.35f * night
        coneMaterial.setEmissiveColor(Color4(0.10f * glow, 0.22f * glow, 0.10f * glow, 1f))
    }

    private var dayPhase = 0.10f

    // ---------------------------------------------------------------- 工具方法

    private fun refreshStage() {
        val stage = stageOf(state.growth)
        if (state.stage != stage) {
            state.stage = stage
        }
        updateStageVisibility()
    }

    private fun updateStageVisibility() {
        val stage = state.stage
        seed.enabled = stage == GrowthStage.SEED
        sprout.enabled = stage == GrowthStage.SPROUT
        treeGroup.enabled = stage == GrowthStage.SAPLING || stage == GrowthStage.FULL
        trunk.enabled = stage != GrowthStage.EMPTY
        coneLow.enabled = stage == GrowthStage.SAPLING || stage == GrowthStage.FULL
        coneMid.enabled = stage == GrowthStage.FULL
        coneTop.enabled = stage == GrowthStage.FULL
    }

    private fun meshEntity(
        mesh: MeshResource,
        material: PhysicallyBasedMaterial,
        position: Vector3,
    ): Entity = Entity().apply {
        components.set(ModelComponent(mesh, material))
        components.get<TransformComponent>()?.position = position
    }

    private fun syncDebug(tag: String) {
        val transform = garden.components.get<TransformComponent>()
        android.util.Log.i(
            "GardenDemo",
            "$tag gardenPos=${transform?.position} gardenScale=${transform?.scaleVector} " +
                "scaleNow=$scaleNow stage=${state.stage} growth=${state.growth}"
        )
    }

    private fun release() {
        soundPool.release()
        soundIds.clear()
        root.destroy()
    }

    companion object {
        private const val FLAKE_COUNT = 28
        private const val WATER_DROPS = 14
        private const val CANDY_BURST = 8
        private const val SHAKE_DURATION = 0.9f
        private const val SNOW_DURATION = 7f
        private const val ELF_PEEK_TIME = 2.6f
        private const val EASTER_EGG_WINDOW = 3000L
        private const val DAY_LENGTH = 96f
        private const val NOTE_ANCHOR_START = 6

        private val CANDY_COLORS = listOf(
            floatArrayOf(0.95f, 0.30f, 0.32f),
            floatArrayOf(0.30f, 0.75f, 0.45f),
            floatArrayOf(0.98f, 0.80f, 0.30f),
            floatArrayOf(0.40f, 0.55f, 0.95f),
        )

        private fun pbr(r: Float, g: Float, b: Float, roughness: Float) =
            PhysicallyBasedMaterial.create().apply {
                setBaseColor(Color4(r, g, b, 1f))
                setRoughness(roughness)
            }

        private fun scaledGrowth(growth: Float): Float {
            val v = growth.coerceIn(0f, 1f)
            return 0.06f + 0.94f * v
        }

        private fun stageOf(growth: Float): GrowthStage = when {
            growth < 0.03f -> GrowthStage.EMPTY
            growth < 0.18f -> GrowthStage.SEED
            growth < 0.45f -> GrowthStage.SPROUT
            growth < 0.75f -> GrowthStage.SAPLING
            else -> GrowthStage.FULL
        }

        /** 作品内时间：白天 -> 黄昏 -> 夜晚 -> 清晨。 */
        private fun nightFactorOf(phase: Float): Float = when {
            phase < 0.45f -> 0f
            phase < 0.58f -> (phase - 0.45f) / 0.13f
            phase < 0.86f -> 1f
            else -> 1f - (phase - 0.86f) / 0.14f
        }.coerceIn(0f, 1f)
    }

    fun dispose() = release()
}
