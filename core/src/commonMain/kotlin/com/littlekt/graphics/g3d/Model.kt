package com.littlekt.graphics.g3d

import com.littlekt.Releasable
import com.littlekt.graphics.Texture
import com.littlekt.graphics.TextureState
import com.littlekt.graphics.g3d.material.Material
import com.littlekt.graphics.g3d.skin.Animation
import com.littlekt.graphics.g3d.skin.MorphBlend
import com.littlekt.graphics.g3d.skin.Skin
import com.littlekt.graphics.g3d.skin.TransformBlend
import com.littlekt.util.datastructure.fastForEach
import com.littlekt.util.datastructure.fastForEachWithIndex
import com.littlekt.util.seconds
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * A node that is usually a parent of one or many [MeshNode]. This class handles animations for any
 * skinned meshes. A loaded model, such as a glTF model, owns the meshes, materials, skins, and
 * textures it created, which are freed with [release]. Copies of the model share these resources.
 *
 * ```
 * val enemy = foxModel.copy()
 * enemy.play("Run")
 * ```
 *
 * @author Colton Daily
 * @date 2/3/2025
 */
open class Model : Node3D(), Releasable {
    val animations = mutableListOf<Animation>()

    private val resources = mutableListOf<Releasable>()

    /** Adds a [resource] this model owns to be released with [release]. */
    fun own(resource: Releasable) {
        if (resources.none { it === resource }) resources += resource
    }

    /**
     * Releases the meshes, materials, skins, and textures this model owns. Any copies of this
     * model can't be rendered after.
     */
    override fun release() {
        resources.fastForEach {
            if (it !is Texture || it.state == TextureState.LOADED) it.release()
        }
        resources.clear()
    }

    /** Set's material for each [MeshPrimitive] child. */
    fun setMaterial(material: Material) {
        forEachMeshPrimitive { it.material = material }
    }

    /** The fade time [play] and [stop] use when none is given. */
    var defaultFade: Duration = 200.milliseconds

    /** The clip last started with [play] or [enableAnimation], or `null` once stopped. */
    var currentAnimation: Animation? = null
        private set

    /** The clip [playLayer] plays over the others, or `null` once its layer has faded out. */
    var layerAnimation: Animation? = null
        private set

    /** The nodes [layerAnimation] poses. */
    var layerMask: Set<Node3D> = emptySet()
        private set

    /** The weight [layerAnimation] is mixed over the other clips with, from 0 to 1. */
    var layerWeight = 0f
        private set

    private var layerTarget = 0f
    private var layerRate = 0f

    private val transformBlends = mutableMapOf<Node3D, TransformBlend>()
    private val morphBlends = mutableMapOf<MeshPrimitive, MorphBlend>()
    private var sharedAnimations = 0

    /** @return the first clip named [name], or `null` if there is none */
    fun findAnimation(name: String): Animation? {
        animations.fastForEach { if (it.name == name) return it }
        return null
    }

    /**
     * Plays the clip named [name], crossfading every other clip out over [fade].
     *
     * @see play
     */
    fun play(
        name: String,
        loop: Boolean = true,
        fade: Duration = defaultFade,
        restart: Boolean = false,
    ): Animation {
        val animation = findAnimation(name) ?: error("Model has no animation named '$name'!")
        return play(animation, loop, fade, restart)
    }

    /**
     * Plays [animation], crossfading every other clip out over [fade]. A clip that isn't already
     * playing, or that has finished, starts from its beginning.
     *
     * @param animation one of [animations]
     * @param loop whether the clip wraps around at its end or holds its last pose
     * @param fade the time to crossfade over, or [Duration.ZERO] to switch at once
     * @param restart whether to start the clip from its beginning even if it's already playing
     * @return [animation]
     */
    fun play(
        animation: Animation,
        loop: Boolean = true,
        fade: Duration = defaultFade,
        restart: Boolean = false,
    ): Animation {
        require(animations.contains(animation)) { "Animation is not one of this model's animations!" }
        val wasLayer = animation === layerAnimation
        if (wasLayer) clearLayer()
        if (restart || (animation.weight <= 0f && !wasLayer) || animation.isFinished) animation.reset()
        animation.loop = loop
        currentAnimation = animation
        animations.fastForEach { fadeTo(it, if (it === animation) 1f else 0f, fade) }
        return animation
    }

    /** Fades every clip out over [fade], the layer's too. */
    fun stop(fade: Duration = defaultFade) {
        currentAnimation = null
        animations.fastForEach { fadeTo(it, 0f, fade) }
        stopLayer(fade)
    }

    /**
     * Plays the clip named [name] over the others on only the nodes in [mask].
     *
     * @see playLayer
     */
    fun playLayer(
        name: String,
        mask: Set<Node3D>,
        loop: Boolean = false,
        fade: Duration = defaultFade,
        restart: Boolean = false,
    ): Animation {
        val animation = findAnimation(name) ?: error("Model has no animation named '$name'!")
        return playLayer(animation, mask, loop, fade, restart)
    }

    /**
     * Plays [animation] over the other clips on only the nodes in [mask], fading it in over [fade],
     * such as an attack on the upper body while the legs keep running. It replaces any clip already
     * on the layer, and leaves the clips [play] blends; [play] of the layer's clip moves it back to
     * them. A clip that isn't already playing, or that has finished, starts from its beginning.
     *
     * @param animation one of [animations]
     * @param mask the nodes to pose, such as [maskOf] the spine
     * @param loop whether the clip wraps around at its end or holds its last pose
     * @param fade the time to fade in over, or [Duration.ZERO] to switch at once
     * @param restart whether to start the clip from its beginning even if it's already playing
     * @return [animation]
     */
    fun playLayer(
        animation: Animation,
        mask: Set<Node3D>,
        loop: Boolean = false,
        fade: Duration = defaultFade,
        restart: Boolean = false,
    ): Animation {
        require(animations.contains(animation)) { "Animation is not one of this model's animations!" }
        val playing = animation === layerAnimation || animation.weight > 0f
        if (restart || !playing || animation.isFinished) animation.reset()
        if (layerAnimation == null) layerWeight = if (animation.weight > 0f) animation.weight.coerceAtMost(1f) else 0f
        if (animation === currentAnimation) currentAnimation = null
        animation.weight = 0f
        animation.fadeTarget = 0f
        animation.fadeRate = 0f
        animation.loop = loop
        layerAnimation = animation
        layerMask = mask
        layerTarget = 1f
        layerRate = if (fade <= Duration.ZERO) 0f else (1f - layerWeight) / fade.seconds
        if (layerRate == 0f) layerWeight = 1f
        return animation
    }

    /** Fades the layer's clip out over [fade]. */
    fun stopLayer(fade: Duration = defaultFade) {
        if (layerAnimation == null) return
        layerTarget = 0f
        if (fade <= Duration.ZERO) clearLayer() else layerRate = layerWeight / fade.seconds
    }

    /** @return [root] and every node below it, as a mask for [playLayer] */
    fun maskOf(root: Node3D): Set<Node3D> = mutableSetOf<Node3D>().also { collect(root, it) }

    /**
     * @return the first node named [rootName] and every node below it, as a mask for [playLayer],
     *   or an empty mask if there's none
     */
    fun maskOf(rootName: String): Set<Node3D> = findNamed(this, rootName)?.let { maskOf(it) } ?: emptySet()

    private fun collect(node: Node3D, into: MutableSet<Node3D>) {
        into += node
        node.children.fastForEach { collect(it, into) }
    }

    private fun findNamed(node: Node3D, name: String): Node3D? {
        if (node.name == name) return node
        node.children.fastForEach { child -> findNamed(child, name)?.let { return it } }
        return null
    }

    private fun clearLayer() {
        layerAnimation = null
        layerMask = emptySet()
        layerWeight = 0f
        layerTarget = 0f
        layerRate = 0f
    }

    fun disableAllAnimations() {
        enableAnimation(-1)
    }

    /** Plays the clip at [animationIdx] at full weight at once, or none if it's out of range. */
    fun enableAnimation(animationIdx: Int) {
        clearLayer()
        currentAnimation = animations.getOrNull(animationIdx)
        animations.fastForEachWithIndex { i, anim ->
            anim.weight = if (i == animationIdx) 1f else 0f
            anim.fadeTarget = anim.weight
            anim.fadeRate = 0f
        }
    }

    /** Sets the blend weight of the clip at [idx] at once, cancelling any fade of it. */
    fun setAnimationWeight(idx: Int, weight: Float) {
        val anim = animations[idx]
        anim.weight = weight
        anim.fadeTarget = weight
        anim.fadeRate = 0f
    }

    override fun onUpdate(dt: Duration) {
        super.onUpdate(dt)
        updateAnimations(dt)
    }

    /**
     * Advances the fades and playing clips by [dt] and poses the model. Called by [onUpdate].
     */
    fun updateAnimations(dt: Duration) {
        if (sharedAnimations != animations.size) shareBlends()
        val seconds = dt.seconds
        var active = 0
        var totalWeight = 0f
        var single: Animation? = null
        val layer = updateLayer(dt)
        animations.fastForEach { anim ->
            if (anim === layer) return@fastForEach
            if (anim.fadeRate > 0f) {
                val step = anim.fadeRate * seconds
                if (abs(anim.fadeTarget - anim.weight) <= step) {
                    anim.weight = anim.fadeTarget
                    anim.fadeRate = 0f
                } else if (anim.fadeTarget > anim.weight) {
                    anim.weight += step
                } else {
                    anim.weight -= step
                }
            }
            if (anim.weight > 0f) {
                anim.advance(dt, notify = anim.fadeRate == 0f || anim.fadeTarget > 0f)
                active++
                totalWeight += anim.weight
                single = anim
            }
        }
        if (active == 0 && layer == null) return
        val only = single
        if (layer == null && active == 1 && only != null && only.weight >= 1f) {
            only.applyPose()
            return
        }
        if (totalWeight < 1f) totalWeight = 1f
        animations.fastForEach { if (it !== layer && it.weight > 0f) it.resetBlend() }
        layer?.resetLayer(layerMask)
        animations.fastForEach { if (it !== layer && it.weight > 0f) it.blend(it.weight) }
        layer?.blendLayer(layerWeight, totalWeight, layerMask)
        animations.fastForEach { if (it !== layer && it.weight > 0f) it.applyBlend(totalWeight) }
        layer?.applyLayer(totalWeight, layerMask)
    }

    private fun updateLayer(dt: Duration): Animation? {
        val layer = layerAnimation ?: return null
        if (layerRate > 0f) {
            val step = layerRate * dt.seconds
            if (abs(layerTarget - layerWeight) <= step) {
                layerWeight = layerTarget
                layerRate = 0f
            } else if (layerTarget > layerWeight) {
                layerWeight += step
            } else {
                layerWeight -= step
            }
        }
        if (layerWeight <= 0f && layerTarget <= 0f) {
            clearLayer()
            return null
        }
        layer.advance(dt, notify = layerTarget > 0f)
        return layer
    }

    private fun fadeTo(animation: Animation, target: Float, fade: Duration) {
        animation.fadeTarget = target
        if (fade <= Duration.ZERO || animation.weight == target) {
            animation.weight = target
            animation.fadeRate = 0f
        } else {
            animation.fadeRate = abs(target - animation.weight) / fade.seconds
        }
    }

    /**
     * Creates a copy of this model that shares its meshes, materials, and textures but has its own
     * nodes, skins, and [animations], so each copy plays its own clips. Releasing the copy frees
     * only the skins it created. The shared resources are still freed by [release] of the loaded
     * model.
     */
    override fun copy(): Model {
        val copy = Model()
        copy.name = name
        copy.frustumCulled = frustumCulled
        copy.visible = visible
        copy.globalTransform = globalTransform
        copy.defaultFade = defaultFade
        copyChildrenTo(copy)

        val nodes = mutableMapOf<Node3D, Node3D>()
        mapCopiedNodes(this, copy, nodes)
        val skins = mutableMapOf<Skin, Skin>()
        val primitives = mutableMapOf<MeshPrimitive, MeshPrimitive>()
        copy.copySkinnedPrimitives(copy, nodes, skins, primitives)

        animations.fastForEach { animation ->
            copy.animations +=
                animation.copy({ nodes[it] ?: it }, { primitives[it] ?: it })
        }
        copy.currentAnimation = currentAnimation?.let { copy.animations[animations.indexOf(it)] }
        copy.layerAnimation = layerAnimation?.let { copy.animations[animations.indexOf(it)] }
        copy.layerMask = layerMask.mapTo(mutableSetOf()) { nodes[it] ?: it }
        copy.layerWeight = layerWeight
        copy.layerTarget = layerTarget
        copy.layerRate = layerRate
        return copy
    }

    private fun mapCopiedNodes(node: Node3D, copy: Node3D, nodes: MutableMap<Node3D, Node3D>) {
        nodes[node] = copy
        val count = minOf(node.childCount, copy.childCount)
        for (i in 0 until count) mapCopiedNodes(node.children[i], copy.children[i], nodes)
    }

    private fun copySkinnedPrimitives(
        node: Node3D,
        nodes: Map<Node3D, Node3D>,
        skins: MutableMap<Skin, Skin>,
        primitives: MutableMap<MeshPrimitive, MeshPrimitive>,
    ) {
        if (node is MeshPrimitiveInstance) {
            val source = node.instanceOf
            val skin = source?.skin
            if (source != null && skin != null && source.bakedAnimations == null) {
                val primitive =
                    primitives.getOrPut(source) {
                        val copiedSkin =
                            skins.getOrPut(skin) {
                                skin.copy(skin.root?.let { nodes[it] ?: it }) { nodes[it] ?: it }
                                    .also { own(it) }
                            }
                        MeshPrimitive(
                                source.mesh,
                                source.material,
                                source.topology,
                                source.stripIndexFormat,
                                copiedSkin,
                                source.morphWeights?.copyOf(),
                            )
                            .also { own(it) }
                    }
                node.remove()
                node.addTo(primitive)
            }
        }
        node.children.fastForEach { copySkinnedPrimitives(it, nodes, skins, primitives) }
    }

    private fun shareBlends() {
        transformBlends.clear()
        morphBlends.clear()
        animations.fastForEach { it.shareBlends(transformBlends, morphBlends) }
        sharedAnimations = animations.size
    }
}
