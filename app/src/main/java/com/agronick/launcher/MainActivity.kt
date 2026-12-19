package com.agronick.launcher

import StaticValues
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.util.Log
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.animation.DecelerateInterpolator
import androidx.core.view.GestureDetectorCompat
import androidx.core.view.doOnPreDraw
import androidx.core.graphics.drawable.toBitmap
import com.google.android.wearable.input.RotaryEncoderHelper
import com.agronick.launcher.presentation.BackToClock
import com.agronick.launcher.presentation.LauncherSettings
import kotlin.math.abs


class MainActivity : Activity(), GestureDetector.OnGestureListener {
    private var wasScrolling = false
    private var draggingBack = false
    private var closing = false
    private lateinit var mDetector: GestureDetectorCompat
    private lateinit var mainView: MainView

    //Bezel scroll listener and conditional parameters for launcher zoom.
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {

        if (event.action == MotionEvent.ACTION_SCROLL && RotaryEncoderHelper.isFromRotaryEncoder(
                event
            )
        ) {

            val delta = -RotaryEncoderHelper.getRotaryAxisValue(event)
            Log.d(
                "MainActivity",
                "Before modification: ${StaticValues.normalAppSize} ${StaticValues.margin}"
            )

            //If bezel is turned clockwise, increase size of icons up to a size of 24.
            if (delta > 0 && StaticValues.normalAppSize <= 24) {
                StaticValues.normalAppSize++
            } else {
                //If bezel is turned counter-clockwise, decrease size of icons down to a size of 12.
                if (StaticValues.normalAppSize >= 12) {
                    StaticValues.normalAppSize--
                }
            }

            mainView.updateIconSize(StaticValues.normalAppSize)
            mainView.updateMarginSize(StaticValues.margin)

            Log.d(
                "MainActivity",
                "After modification: ${StaticValues.normalAppSize} ${StaticValues.margin}"
            )
            return true

        }
        return super.onGenericMotionEvent(event)

    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mainView = MainView(this.baseContext, getInstalledApps())
        mainView.setBackgroundColor(Color.BLACK)
        if (savedInstanceState != null) {
            mainView.offsetLeft = savedInstanceState.getFloat("offsetLeft")
            mainView.offsetTop = savedInstanceState.getFloat("offsetTop")
        }

        setContentView(mainView)
        if (savedInstanceState == null) slideIn()
        mainView.onPackageClick = this::onPackageClick

        mDetector = GestureDetectorCompat(this, this)
        mDetector.setIsLongpressEnabled(true)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        slideIn()
    }

    private fun slideIn() {
        mainView.doOnPreDraw { view ->
            view.animate().cancel()
            view.translationY = view.height.toFloat()
            view.animate().translationY(0f)
                .setDuration(440L)
                .setInterpolator(DecelerateInterpolator(1.25f))
                .start()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (closing) return true
        val handled = mDetector.onTouchEvent(event)
        if (draggingBack) {
            when (event.actionMasked) {
                MotionEvent.ACTION_UP -> settleBack(mainView.translationX >= mainView.width * .25f)
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> settleBack(false)
            }
            return true
        }
        return if (handled) {
            true
        } else if (mainView.reorderer != null) {
            mainView.handleLongPress(event)
            return true
        } else if (wasScrolling && event.action == MotionEvent.ACTION_UP) {
            mainView.checkOverPanLimit()
            wasScrolling = false
            return true
        } else {
            super.onTouchEvent(event)
        }
    }

    private fun settleBack(dismiss: Boolean) {
        draggingBack = false
        closing = dismiss
        mainView.animate()
            .translationX(if (dismiss) mainView.width.toFloat() else 0f)
            .setDuration(if (dismiss) 260L else 200L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                if (dismiss) {
                    finish()
                    @Suppress("DEPRECATION")
                    overridePendingTransition(0, 0)
                }
            }.start()
    }

    fun onPackageClick(pkg: PInfo) {
        if (pkg.pname != null && pkg.activityName != null) {
            val name = ComponentName(pkg.pname!!, pkg.activityName!!)
            val i = Intent(Intent.ACTION_MAIN)
            i.addCategory(Intent.CATEGORY_LAUNCHER)
            i.flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            i.component = name
            startActivity(i)
        }
    }

    private fun getInstalledApps(): List<PInfo> {
        val mainIntent = Intent(Intent.ACTION_MAIN, null)
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER)

        val appName = applicationContext.packageName
        // Rasterize adaptive icons once at the maximum grid diameter.
        val iconPixels = (50 * resources.displayMetrics.density).toInt()
        val packages = packageManager.queryIntentActivities(mainIntent, 0).mapNotNull {
            if (it.activityInfo.packageName == appName || it.activityInfo.packageName == "com.agronick.launcher") {
                return@mapNotNull null
            }

            PInfo(
                appname = it.activityInfo.packageName,
                pname = it.activityInfo.packageName,
                icon = BitmapDrawable(resources, it.activityInfo.loadIcon(packageManager)
                    .toBitmap(iconPixels, iconPixels)),
                activityName = it.activityInfo.name,
            )
        }.toMutableList()

        packages.add(
            PInfo(
                appname = appName,
                pname = appName,
                icon = getDrawable(R.mipmap.clock),
                activityName = BackToClock::class.java.name,
            )
        )
        packages.add(
            PInfo(
                appname = appName,
                pname = appName,
                icon = getDrawable(R.mipmap.ic_settings),
                activityName = LauncherSettings::class.java.name,
            )
        )
        return packages
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putFloat("offsetLeft", mainView.offsetLeft)
        outState.putFloat("offsetTop", mainView.offsetTop)
        super.onSaveInstanceState(outState)
    }

    override fun onPause() {
        super.onPause()
        mainView.animate().cancel()
        draggingBack = false
        closing = false
        wasScrolling = false
        mainView.translationX = 0f
        mainView.translationY = 0f
        mainView.openingApp = null
        mainView.allHidden = true
        mainView.invalidate()
    }

    override fun onResume() {
        super.onResume()
        if (mainView.allHidden) {
            mainView.allHidden = false
            mainView.invalidate()
        }
    }

    override fun onDown(e: MotionEvent): Boolean {
        wasScrolling = false
        return false
    }

    override fun onShowPress(e: MotionEvent) {

    }

    override fun onSingleTapUp(e: MotionEvent): Boolean {
        mainView.handleClick(e.x, e.y)
        return true
    }

    override fun onScroll(
        e1: MotionEvent?,
        e2: MotionEvent,
        distanceX: Float,
        distanceY: Float
    ): Boolean {
        if (!wasScrolling && !draggingBack && e1 != null && e2.pointerCount == 1 &&
            mainView.reorderer == null && e1.x <= mainView.width * .14f &&
            e2.x - e1.x > abs(e2.y - e1.y) * 1.25f) {
            mainView.animate().cancel()
            mainView.translationY = 0f
            draggingBack = true
        }
        if (draggingBack && e1 != null) {
            mainView.translationX = (e2.x - e1.x).coerceAtLeast(0f)
            return true
        }
        mainView.offsetLeft -= distanceX
        mainView.offsetTop -= distanceY
        mainView.prepareInvalidate()
        wasScrolling = true
        return true
    }

    override fun onLongPress(e: MotionEvent) {
        mainView.handleLongPress(e)
    }

    override fun onFling(
        e1: MotionEvent?,
        e2: MotionEvent,
        velocityX: Float,
        velocityY: Float
    ): Boolean {
        return false
    }
}
