package com.agronick.launcher

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.MotionEvent
import android.view.Gravity
import android.view.WindowManager
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.abs

class DrawerService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private val displays by lazy { getSystemService(DisplayManager::class.java) }
    private val watchDisplay get() = displays.getDisplay(Display.DEFAULT_DISPLAY)
    private val awake get() = power.isInteractive && watchDisplay?.state == Display.STATE_ON && !keyguard.isKeyguardLocked
    private val manager by lazy { getSystemService(WindowManager::class.java) }
    private var edge: SwipeHandle? = null
    private var attachedTo = -1
    private var direct = 0
    private var fallback = 0
    // The quick panel can take focus without sending a Samsung UI event.
    private val guard = object : Runnable {
        override fun run() {
            if (edge == null) return
            if (!awake || windows.none { it.id == attachedTo && it.isFocused }) {
                hideEdge()
                return
            }
            handler.postDelayed(this, 300L)
        }
    }
    private val screen = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) {}
        override fun onDisplayRemoved(id: Int) {}
        override fun onDisplayChanged(id: Int) {
            if (id != Display.DEFAULT_DISPLAY) return
            if (!awake) {
                hideEdge()
                handler.removeCallbacks(settled)
            } else if (edge == null) {
                scheduleCheck()
                recheckAfterTransition()
            }
        }
    }
    private var pending = false
    private var handled = false
    private var lastLaunch = -2000L
    private val inspect = Runnable {
        pending = false
        checkDrawer()
    }
    private val settled = Runnable { if (edge == null && awake) checkDrawer() }

    private fun recheckAfterTransition() {
        handler.removeCallbacks(settled)
        handler.postDelayed(settled, 350L)
        handler.postDelayed(settled, 950L)
    }

    override fun onServiceConnected() {
        displays.registerDisplayListener(screen, handler)
        scheduleCheck()
        recheckAfterTransition()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            if (edge != null && event.windowId == attachedTo &&
                event.windowChanges and (AccessibilityEvent.WINDOWS_CHANGE_REMOVED or
                    AccessibilityEvent.WINDOWS_CHANGE_FOCUSED) != 0) hideEdge()
            if (power.isInteractive && event.windowChanges and
                AccessibilityEvent.WINDOWS_CHANGE_FOCUSED != 0) scheduleCheck()
            return
        }
        if (event.packageName != SYSTEM_UI || !power.isInteractive) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            event.className !in containers) return
        scheduleCheck()
    }

    private fun scheduleCheck() {
        if (pending) return
        pending = true
        handler.postDelayed(inspect, 40L)
    }

    private fun AccessibilityNodeInfo.fullScreen(id: String, bounds: Rect): Boolean =
        findAccessibilityNodeInfosByViewId("$SYSTEM_UI:id/$id").any { node ->
            node.isVisibleToUser && Rect().also { node.getBoundsInScreen(it) } == bounds
        }

    override fun dump(fd: java.io.FileDescriptor, writer: java.io.PrintWriter, args: Array<out String>) {
        writer.println("edge=${edge != null} direct=$direct fallback=$fallback")
    }

    private fun checkDrawer() {
        if (!awake) return hideEdge()
        val root = rootInActiveWindow ?: return hideEdge()
        if (root.packageName != SYSTEM_UI) return hideEdge()
        if (windows.none { it.id == root.windowId && it.isFocused }) return hideEdge()
        val bounds = Rect().also { root.getBoundsInScreen(it) }
        if (bounds.isEmpty) return hideEdge()
        if (!root.fullScreen("launcher_tray", bounds) ||
            !root.fullScreen("apps_recycler_view", bounds)) {
            if (root.fullScreen("item_watchface", bounds)) {
                handled = false
                showEdge(root.windowId, bounds)
            } else hideEdge()
            return
        }
        hideEdge()
        val now = SystemClock.uptimeMillis()
        if (handled || now - lastLaunch < 800L) return

        // Close just the confirmed drawer so Back from Flattery returns to the dial.
        handled = true
        if (performGlobalAction(GLOBAL_ACTION_BACK)) {
            fallback++
            openLauncher()
        }
    }

    private fun openLauncher() {
        hideEdge()
        lastLaunch = SystemClock.uptimeMillis()
        startActivity(Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }

    private fun showEdge(windowId: Int, bounds: Rect) {
        if (edge != null && attachedTo == windowId) return
        hideEdge()
        val width = bounds.width() * 3 / 5
        val height = bounds.height() * 14 / 100
        val params = WindowManager.LayoutParams(width, height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            title = "FlatterySwipe"
            setFitInsetsTypes(0)
        }
        val handle = SwipeHandle()
        try {
            manager.addView(handle, params)
            edge = handle
            attachedTo = windowId
            handler.removeCallbacks(settled)
            handler.postDelayed(guard, 300L)
        } catch (_: WindowManager.BadTokenException) {
            // The service disconnected while a display update was pending.
        }
    }

    private fun hideEdge() {
        val host = edge ?: return
        handler.removeCallbacks(guard)
        edge = null
        attachedTo = -1
        manager.removeView(host)
        if (awake) recheckAfterTransition()
    }

    private inner class SwipeHandle : View(this@DrawerService) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xA0FFFFFF.toInt() }
        private var startX = 0f
        private var startY = 0f
        private var tracking = false

        override fun onDraw(canvas: Canvas) {
            canvas.drawRoundRect(width * .36f, height * .74f, width * .64f, height * .82f, 4f, 4f, paint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    tracking = awake
                }
                MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> if (tracking) {
                    val up = startY - event.rawY
                    val across = abs(event.rawX - startX)
                    if (up > height * .52f && up > across * 1.2f) {
                        tracking = false
                        handler.post {
                            if (awake && edge === this && windows.any { it.id == attachedTo && it.isFocused }) {
                                direct++
                                openLauncher()
                            }
                        }
                    }
                    if (event.actionMasked == MotionEvent.ACTION_UP) tracking = false
                }
                else -> tracking = false
            }
            return true
        }
    }

    override fun onInterrupt() {
        hideEdge()
        handler.removeCallbacks(inspect)
        handler.removeCallbacks(settled)
        pending = false
    }

    override fun onDestroy() {
        displays.unregisterDisplayListener(screen)
        onInterrupt()
        super.onDestroy()
    }

    private companion object {
        const val SYSTEM_UI = "com.samsung.android.wearable.sysui"
        val containers = setOf("android.view.ViewGroup", "android.widget.FrameLayout",
            "android.widget.RelativeLayout", "androidx.recyclerview.widget.RecyclerView")
    }
}
