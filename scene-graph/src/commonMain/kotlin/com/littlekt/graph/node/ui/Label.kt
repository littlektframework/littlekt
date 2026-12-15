package com.littlekt.graph.node.ui

import com.littlekt.graph.SceneGraph
import com.littlekt.graph.node.Node
import com.littlekt.graph.node.addTo
import com.littlekt.graph.node.annotation.SceneGraphDslMarker
import com.littlekt.graph.node.resource.Theme
import com.littlekt.graphics.*
import com.littlekt.graphics.g2d.Batch
import com.littlekt.graphics.g2d.font.TextureFont
import com.littlekt.graphics.g2d.font.GlyphLayout
import com.littlekt.graphics.g2d.shape.ShapeRenderer
import com.littlekt.math.MutableVec2f
import com.littlekt.math.Vec2f
import com.littlekt.math.geom.Angle
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

@PublishedApi
internal fun createLabel(text: String?): Label =
    Label().also {
        if (text != null) it.text = text
    }

/**
 * Adds a [Label] to the current [Node] as a child and then triggers the [callback].
 *
 * @param text the text of the label
 * @param modifier the [Modifier] to apply
 * @param callback the block to configure the node
 */
@OptIn(ExperimentalContracts::class)
inline fun Node.label(
    text: String? = null,
    modifier: Modifier = Modifier,
    callback: @SceneGraphDslMarker Label.() -> Unit = {},
): Label {
    contract { callsInPlace(callback, InvocationKind.EXACTLY_ONCE) }
    return createLabel(text).addTo(this, modifier, callback)
}

/**
 * Adds a [Label] to the current [SceneGraph.root] as a child and then triggers the [callback].
 *
 * @param text the text of the label
 * @param modifier the [Modifier] to apply
 * @param callback the block to configure the node
 */
@OptIn(ExperimentalContracts::class)
inline fun SceneGraph<*>.label(
    text: String? = null,
    modifier: Modifier = Modifier,
    callback: @SceneGraphDslMarker Label.() -> Unit = {},
): Label {
    contract { callsInPlace(callback, InvocationKind.EXACTLY_ONCE) }
    return root.label(text, modifier = modifier, callback = callback)
}

/**
 * A [Control] that renders text with a specified [TextureFont].
 *
 * @author Colton Daily
 * @date 1/8/2022
 */
open class Label : Control() {

    private val scaledText = ScaledText()
    private val layout = GlyphLayout()
    private var laidOutWidth = 0f
    private var laidOutHeight = 0f

    private var _fontScale = MutableVec2f(1f)

    /** The scale of the font. */
    var fontScale: Vec2f
        get() = _fontScale
        set(value) {
            if (value == _fontScale) return
            if (value.x == 0f || value.y == 0f) {
                _fontScale.set(value)
                if (value.x == 0f) {
                    _fontScale.x = 0.1f
                }
                if (value.y == 0f) {
                    _fontScale.y = 0.1f
                }
            } else {
                _fontScale.set(value)
            }
            onMinimumSizeChanged()
        }

    /** The scale of the font on the x-axis. */
    var fontScaleX: Float
        get() = _fontScale.x
        set(value) {
            if (value == _fontScale.x) return
            if (value == 0f) {
                _fontScale.x = value + 0.1f
            } else {
                _fontScale.x = value
            }
            onMinimumSizeChanged()
        }

    /** The scale of the font on the y-axis. */
    var fontScaleY: Float
        get() = _fontScale.y
        set(value) {
            if (value == _fontScale.y) return
            if (value == 0f) {
                _fontScale.y = value + 0.1f
            } else {
                _fontScale.y = value
            }
            onMinimumSizeChanged()
        }

    /** The color of the text. */
    var fontColor: Color
        get() = getThemeColor(themeVars.fontColor)
        set(value) {
            colorOverrides[themeVars.fontColor] = value
        }

    /** The [TextureFont] that this label should use to draw with. */
    var font: TextureFont
        get() = getThemeFont(themeVars.font)
        set(value) {
            fontOverrides[themeVars.font] = value
            onMinimumSizeChanged()
        }

    /** The vertical alignment of the text. */
    var verticalAlign: VAlign = VAlign.BOTTOM
        set(value) {
            if (value == field) return
            field = value
            onMinimumSizeChanged()
        }

    /** The horizontal alignment of the text. */
    var horizontalAlign: HAlign = HAlign.LEFT
        set(value) {
            if (value == field) return
            field = value
            onMinimumSizeChanged()
        }

    /** The label's text. */
    var text: String = ""
        set(value) {
            if (value == field) return
            field = value
            onMinimumSizeChanged()
        }

    /** The overflow text to display if the text is cut off. E.g `...`. */
    var ellipsis: String? = null
        set(value) {
            if (value == field) return
            field = value
            onMinimumSizeChanged()
        }

    /** `true` to allow the text to wrap to the next line. */
    var wrap: Boolean = false
        set(value) {
            if (value == field) return
            field = value
            onMinimumSizeChanged()
        }

    /** The extra space, in pixels, added between each glyph of a line. */
    var letterSpacing: Float = 0f
        set(value) {
            if (value == field) return
            field = value
            onMinimumSizeChanged()
        }

    /** The extra space, in pixels, added between each line. */
    var lineSpacing: Float = 0f
        set(value) {
            if (value == field) return
            field = value
            onMinimumSizeChanged()
        }

    /** `true` to stretch wrapped lines to the width of the label by widening their spaces. */
    var justify: Boolean = false
        set(value) {
            if (value == field) return
            field = value
            onMinimumSizeChanged()
        }

    /** Convert the text to all uppercase. */
    var uppercase: Boolean = false
        set(value) {
            if (value == field) return
            field = value
            onMinimumSizeChanged()
        }

    init {
        mouseFilter = MouseFilter.IGNORE
        verticalSizing = SizeFlag.SHRINK_CENTER
    }

    override fun onHierarchyChanged(flag: Int) {
        super.onHierarchyChanged(flag)
        if (flag == SIZE_DIRTY && (parent is Container || sizeChangedSinceLayout())) {
            onMinimumSizeChanged()
        }
    }

    override fun render(batch: Batch, camera: Camera, shapeRenderer: ShapeRenderer) {
        if (
            scaledText.font == null ||
                pixelScale != scaledText.pixelScale ||
                sizeChangedSinceLayout()
        ) {
            onMinimumSizeChanged()
        }
        scaledText.cache.let {
            tempColor.set(color).mul(fontColor)
            it.tint(tempColor)
            if (globalRotation != Angle.ZERO || globalScaleX != 1f || globalScaleY != 1f) {
                applyTransform(batch)
                it.setPosition(0f, 0f)
                scaledText.draw(batch)
                resetTransform(batch)
            } else {
                it.setPosition(scaledText.snap(globalX), scaledText.snap(globalY))
                scaledText.draw(batch)
            }
        }
    }

    override fun calculateMinSize() {
        if (!minSizeInvalid) return

        layout()

        minSizeInvalid = false
    }

    private fun sizeChangedSinceLayout() = width != laidOutWidth || height != laidOutHeight

    private fun layout() {
        laidOutWidth = width
        laidOutHeight = height
        val font = scaledText.update(font, pixelScale)
        val ratio = scaledText.ratio
        val fontScaleX = fontScaleX / ratio
        val fontScaleY = fontScaleY / ratio
        val text = if (uppercase) text.uppercase() else text

        var tx = 0f
        val textWidth: Float

        if (wrap || text.contains("\n")) {
            layout.setText(
                font,
                text,
                Color.WHITE,
                width,
                scaleX = fontScaleX,
                scaleY = fontScaleY,
                align = horizontalAlign,
                wrap = wrap,
                truncate = ellipsis,
                letterSpacing = letterSpacing,
                lineSpacing = lineSpacing,
                justify = justify,
            )
            textWidth = layout.width

            if (horizontalAlign != HAlign.LEFT) {
                tx +=
                    if (horizontalAlign == HAlign.RIGHT) {
                        width - textWidth
                    } else {
                        (width - textWidth) / 2
                    }
            }
        } else {
            textWidth = width
        }

        layout.setText(
            font,
            text,
            Color.WHITE,
            textWidth,
            scaleX = fontScaleX,
            scaleY = fontScaleY,
            horizontalAlign,
            wrap,
            ellipsis,
            letterSpacing,
            lineSpacing,
            justify,
        )

        val lineHeight = font.metrics.lineHeight * fontScaleY
        val textTop = lineHeight
        val lastLineY = if (layout.runs.isEmpty()) lineHeight else layout.runs.last().y
        val textBottom = lastLineY - lineHeight

        val ty =
            when (verticalAlign) {
                VAlign.TOP -> height - textTop
                VAlign.BOTTOM -> -textBottom
                else -> (height - textTop - textBottom) * 0.5f
            }.let { scaledText.snap(it) }

        scaledText.cache.setText(
            layout,
            scaledText.snap(tx) - originX,
            ty - originY,
            fontScaleX,
            fontScaleY,
        )
        _internalMinWidth = layout.width
        _internalMinHeight = textTop - textBottom
    }

    class ThemeVars {
        val fontColor = "fontColor"
        val font = "font"
    }

    companion object {
        private val tempColor = MutableColor()

        /** [Theme] related variable names when setting theme values for a [Label] */
        val themeVars = ThemeVars()
    }
}
