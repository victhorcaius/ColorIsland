/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Region
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceControl
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.victhorcaius.colorisland.island.LocalGlass
import com.victhorcaius.colorisland.island.WindowGlass
import com.victhorcaius.colorisland.util.quietly
import com.victhorcaius.colorisland.util.runCatchingLogged
import java.lang.reflect.Proxy

/**
 * The window the island is drawn in: as wide as the screen, from its upper edge down. Only the island itself takes a
 * touch ([touchable]), everything around it belongs to the app below.
 */
internal class IslandWindow(
    private val service: AccessibilityService,
    private val owners: OverlayViewTreeOwners,
    /** A touch outside the island; it also reaches the app below. */
    private val onOutside: () -> Unit,
    /** Back, while the island has the keyboard. */
    private val onBack: () -> Unit,
    /** Where the window's own corner is on the screen, px. */
    private val onOrigin: (x: Int, y: Int) -> Unit,
    /** Whether there is a status bar, told by Android whenever that changes: nobody has to ask again and again. */
    private val onBar: (Boolean) -> Unit,
    /** The view everything is in, before it is on the screen. */
    private val onView: (View) -> Unit
) {
    private val manager = service.getSystemService(WindowManager::class.java)
    private var view: IslandHostView? = null
    private var params: LayoutParams? = null
    private var touch = Rect()
    private var tallNow = false
    private var typingNow = false

    val shown: Boolean get() = view != null

    /** [smallHeight] is enough for the capsule, [tallHeight] for an open card. */
    var smallHeight = 0
        set(value) {
            field = value
            apply()
        }
    var tallHeight = 0
        set(value) {
            field = value
            apply()
        }

    fun show(content: @Composable () -> Unit) {
        if (view != null) return
        val host = IslandHostView(service, onOutside, onBack).apply {
            setViewTreeLifecycleOwner(owners)
            setViewTreeViewModelStoreOwner(owners)
            setViewTreeSavedStateRegistryOwner(owners)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent(content)
            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                val at = IntArray(2)
                v.getLocationOnScreen(at)
                onOrigin(at[0], at[1])
            }
            onView(this)
            setOnApplyWindowInsetsListener { v, insets ->
                onBar(insets.isVisible(WindowInsets.Type.statusBars()))
                v.onApplyWindowInsets(insets)
            }
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    answerRegion(v)
                    pushRegion()
                }

                override fun onViewDetachedFromWindow(v: View) = Unit
            })
        }
        val p = makeParams()
        runCatchingLogged(TAG, "Island window not added") {
            view = host
            params = p
            manager.addView(host, p)
        } ?: run {
            view = null
            params = null
        }
    }

    fun hide() {
        val old = view ?: return
        old.removeCallbacks(calm)
        fast = false
        view = null
        params = null
        tallNow = false
        runCatchingLogged(TAG, "Island window not removed") { manager.removeViewImmediate(old) }
    }

    fun tall(on: Boolean) {
        if (tallNow == on) return
        tallNow = on
        apply()
    }

    /**
     * Something is about to move. A window that has been still is drawn with fewer frames at first, which is just when the
     * island opens; so it asks for all of them, and only then. One movement often follows the other: it lets go a little later.
     */
    fun moving(on: Boolean) {
        val host = view ?: return
        host.removeCallbacks(calm)
        if (on) {
            fast = true
            ask(host, true)
        } else if (fast) host.postDelayed(calm, CALM_MS)
    }

    private var fast = false
    private val calm = Runnable {
        fast = false
        view?.let { ask(it, false) }
    }

    /** The most frames the screen can show in a second. */
    val fullRate: Float get() = view?.display?.supportedModes?.maxOfOrNull { it.refreshRate } ?: 60f

    private fun ask(host: IslandHostView, all: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val rate = if (all) View.REQUESTED_FRAME_RATE_CATEGORY_HIGH else View.REQUESTED_FRAME_RATE_CATEGORY_NO_PREFERENCE
            host.requestedFrameRate = rate
            for (i in 0 until host.childCount) host.getChildAt(i).requestedFrameRate = rate
        }
        // The same said to the system's compositor itself, which does not wait until frames have come. 0 takes it back
        quietly {
            val root = View::class.java.getDeclaredMethod("getViewRootImpl").invoke(host) ?: return
            val surface = root.javaClass.getMethod("getSurfaceControl").invoke(root) as SurfaceControl
            if (surface.isValid) SurfaceControl.Transaction().use {
                it.setFrameRate(surface, if (all) fullRate else 0f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT).apply()
            }
        }
    }

    fun typing(on: Boolean) {
        if (typingNow == on) return
        typingNow = on
        apply()
        if (on) view?.requestFocus()
    }

    /** Window px. Empty: the island takes no touch at all. */
    fun touchable(rect: Rect) {
        if (touch == rect) return
        val wasEmpty = touch.isEmpty
        touch = Rect(rect)
        if (wasEmpty != touch.isEmpty) apply()
        pushRegion()
    }

    private fun pushRegion() {
        val host = view ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatchingLogged(TAG, "Touch area not set") { host.rootSurfaceControl?.setTouchableRegion(Region(touch)) }
        } else host.requestLayout()
    }

    /**
     * Before Android 13 a window is asked for its touch area each time it is laid out, by an interface that is not public.
     * Without an answer the whole window would take the touch.
     */
    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun answerRegion(host: View) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
        runCatchingLogged(TAG, "Touch area not answered") {
            val listener = Class.forName("android.view.ViewTreeObserver\$OnComputeInternalInsetsListener")
            val info = Class.forName("android.view.ViewTreeObserver\$InternalInsetsInfo")
            val how = info.getMethod("setTouchableInsets", Int::class.javaPrimitiveType)
            val area = info.getField("touchableRegion")
            val answer = Proxy.newProxyInstance(listener.classLoader, arrayOf(listener)) { me, method, args ->
                when (method.name) {
                    "onComputeInternalInsets" -> {
                        how.invoke(args[0], TOUCHABLE_REGION)
                        (area.get(args[0]) as Region).set(touch)
                    }
                    "hashCode" -> return@newProxyInstance System.identityHashCode(me)
                    "equals" -> return@newProxyInstance me === args[0]
                    "toString" -> return@newProxyInstance TAG
                }
                null
            }
            ViewTreeObserver::class.java.getMethod("addOnComputeInternalInsetsListener", listener).invoke(host.viewTreeObserver, answer)
        }
    }

    private fun flags(): Int {
        var flags = LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (!typingNow) flags = flags or LayoutParams.FLAG_NOT_FOCUSABLE
        if (touch.isEmpty) flags = flags or LayoutParams.FLAG_NOT_TOUCHABLE
        return flags
    }

    private fun height() = (if (tallNow) tallHeight else smallHeight).coerceAtLeast(1)

    private fun makeParams() = LayoutParams(
        LayoutParams.MATCH_PARENT, height(), LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags(), PixelFormat.TRANSLUCENT
    ).apply {
        title = "ColorIsland"
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        // The status bar and the hole are what it is about: no room is left for them
        fitInsetsTypes = 0
        softInputMode = LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        windowAnimations = 0
    }

    private fun apply() {
        val host = view ?: return
        val p = params ?: return
        val height = height()
        val flags = flags()
        if (p.height == height && p.flags == flags) return
        p.height = height
        p.flags = flags
        runCatchingLogged(TAG, "Island window not updated") { manager.updateViewLayout(host, p) }
    }

    private companion object {
        const val TAG = "IslandWindow"
        const val CALM_MS = 400L

        /** InternalInsetsInfo.TOUCHABLE_INSETS_REGION */
        const val TOUCHABLE_REGION = 3
    }
}

private val Unread = Modifier.clearAndSetSemantics { }

private class IslandHostView(
    context: Context,
    private val onOutside: () -> Unit,
    private val onBack: () -> Unit
) : AbstractComposeView(context) {
    private var body by mutableStateOf<(@Composable () -> Unit)?>(null)

    override var shouldCreateCompositionOnAttachedToWindow: Boolean = false
        private set

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    fun setContent(content: @Composable () -> Unit) {
        shouldCreateCompositionOnAttachedToWindow = true
        body = content
        if (isAttachedToWindow) createComposition()
    }

    @Composable
    override fun Content() {
        CompositionLocalProvider(LocalGlass provides glass) {
            Box(Modifier.fillMaxSize().then(if (read) Modifier else Unread)) { body?.invoke() }
        }
    }

    /**
     * Somebody has the screen read to them. Without that the island keeps quiet: its own service counts as an accessibility
     * service, for which Compose would go through all cards again and again, most of all while they open.
     */
    private var read by mutableStateOf(false)
    private val accessibility = context.getSystemService(AccessibilityManager::class.java)
    private val exploring = AccessibilityManager.TouchExplorationStateChangeListener { read = it }

    private val glass = WindowGlass(this)

    override fun onAttachedToWindow() {
        glass.attach()
        read = accessibility.isTouchExplorationEnabled
        accessibility.addTouchExplorationStateChangeListener(exploring)
        super.onAttachedToWindow()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        glass.detach()
        accessibility.removeTouchExplorationStateChangeListener(exploring)
    }

    override fun getAccessibilityClassName(): CharSequence = javaClass.name

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            onOutside()
            return true
        }
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) onBack()
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
