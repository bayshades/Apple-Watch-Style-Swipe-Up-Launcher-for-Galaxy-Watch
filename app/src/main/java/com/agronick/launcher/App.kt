package com.agronick.launcher

import android.graphics.Canvas
import util.geometry.Circle
import util.geometry.Vector2
import kotlin.math.sqrt


class App(val pkgInfo: PInfo, var size: Int) {
    var left = 0.0f
    var top = 0.0f
    var zIndex = -1
    var hidden = false
    var assignedPos: Pair<Int, Int>? = null
    private var drawX = 0f
    private var drawY = 0f
    private var drawRadius = -1f

    fun copy(): App {
        val other = App(pkgInfo, size)
        other.left = left
        other.top = top
        return other
    }

    fun drawNormal(canvas: Canvas) {
        if (!hidden && drawRadius >= 0f) {
            draw(canvas, drawRadius.coerceAtLeast(10f), drawX, drawY)
        }
    }

    fun prepare(faceCircle: Circle, checkCollisions: Boolean = true) {
        drawX = left
        drawY = top
        drawRadius = size.toFloat()
        if (!checkCollisions) return

        val dx = left - faceCircle.c.x
        val dy = top - faceCircle.c.y
        val distance = sqrt(dx * dx + dy * dy)
        val remaining = faceCircle.r - distance
        if (remaining < -size) {
            drawRadius = -1f
        } else if (remaining < size && distance > 0f) {
            // The visible diameter runs from the icon's inner edge to the watch rim.
            drawRadius = (size + remaining) * 0.5f
            val shift = (size - drawRadius) / distance
            drawX -= shift * dx
            drawY -= shift * dy
        }
    }

    private fun draw(canvas: Canvas, radius: Float, x: Float, y: Float) {
        if (pkgInfo.icon == null) return
        pkgInfo.icon!!.setBounds(
            (x - radius).toInt(),
            (y - radius).toInt(),
            (x + radius).toInt(),
            (y + radius).toInt()
        )
        pkgInfo.icon!!.draw(canvas)
    }

    fun distance(point: Vector2): Float {
        if (drawRadius < 0f) return Float.POSITIVE_INFINITY
        val dx = drawX - point.x
        val dy = drawY - point.y
        return sqrt(dx * dx + dy * dy)
    }

    fun radius(): Float {
        return drawRadius
    }

    override fun toString(): String {
        return pkgInfo.pname ?: "Unmapped"
    }
}
