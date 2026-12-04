package dev.drewett.vista.data.tv

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import dev.drewett.vista.data.system.Platform

/**
 * Switches a Fire TV smart TV (e.g. Hisense U6 Fire TV) to one of its HDMI inputs.
 *
 * Fire OS keeps every input-switch entry point behind Amazon-only permissions (TUNE_INPUT,
 * SET_UPDATE_INPUT_STATE, the InputSwitchReceiver broadcast) and its adbd refuses connections from apps
 * on the TV. What an app can do is open Amazon's own home, where the Inputs tab lists one tile per input.
 * [request] opens it; Vista's accessibility service then presses the Inputs tab and the input's tile
 * ([onLauncherWindow]). Amazon's player then shows the input, so picture mode, game mode and VRR behave
 * exactly as when the viewer picks the input themselves.
 *
 * Tiles are matched by their content description: the name chosen in Settings › Inputs (Fire OS only
 * offers preset names) or the default "HDMIn".
 */
object FireTvInputSwitch {
    data class Target(val port: Int, val names: List<String>)

    val STEAM_MACHINE = Target(3, listOf("Game Console", "HDMI3"))
    val PLAYSTATION = Target(4, listOf("PlayStation", "HDMI4"))

    private const val LAUNCHER = "com.amazon.tv.launcher"
    private val AMAZON_HOME = ComponentName(LAUNCHER, "com.amazon.tv.launcher.ui.HomeActivity_vNext")
    private const val INPUTS_TAB_ID = "com.amazon.tv.launcher:id/nav_bar_inputs_text_icon"
    private const val TIMEOUT_MS = 8_000L
    private const val POLL_MS = 200L
    private const val TAG = "VistaInputs"

    @Volatile private var pending: Target? = null
    @Volatile private var deadline = 0L
    private var lastTabClick = 0L
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var settleUntil = 0L

    /** True while a switch is driving Amazon's home; the Home redirect must leave it alone. */
    val active: Boolean get() = pending != null && SystemClock.elapsedRealtime() < deadline

    /**
     * Also true for a moment after the tile is pressed: Amazon's home stays in front until its player
     * takes over, and the Home redirect would otherwise pull Vista back over the input.
     */
    val holdsHomeRedirect: Boolean get() = active || SystemClock.elapsedRealtime() < settleUntil

    /** Fire TV smart TVs only: sticks and boxes have no HDMI inputs of their own. */
    fun available(context: Context): Boolean = Platform.isFireOs(context) && runCatching {
        (context.getSystemService(Context.TV_INPUT_SERVICE) as android.media.tv.TvInputManager).tvInputList
            .any { it.type == android.media.tv.TvInputInfo.TYPE_HDMI }
    }.getOrDefault(false)

    /** Vista's accessibility service, while connected: reads the window currently in front. */
    @Volatile var activeWindowRoot: (() -> AccessibilityNodeInfo?)? = null

    /** Starts switching to [target]. Needs Vista's accessibility service, which also runs the Home redirect. */
    fun request(context: Context, target: Target) {
        val app = context.applicationContext
        if (!available(app)) return
        if (activeWindowRoot == null) { fail(app, target, "Vista's Home redirect is off, so it can't press Amazon's Inputs tiles."); return }
        pending = target
        deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        lastTabClick = 0L
        main.removeCallbacksAndMessages(null)
        Log.i(TAG, "switching to HDMI ${target.port}")
        val started = runCatching {
            app.startActivity(Intent(Intent.ACTION_MAIN).setComponent(AMAZON_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!started) { pending = null; fail(app, target, "Amazon's home screen didn't open."); return }
        // Window events from the launcher are sparse and may arrive before its window is in front,
        // so also look at the front window a few times a second until the tile is pressed.
        val poll = object : Runnable {
            override fun run() {
                if (pending !== target) return
                if (!active) { pending = null; fail(app, target, "Amazon's Inputs tab didn't respond."); return }
                step(activeWindowRoot?.invoke())
                if (pending === target) main.postDelayed(this, POLL_MS)
            }
        }
        main.postDelayed(poll, POLL_MS)
    }

    /** Called by the accessibility service for launcher window events while [holdsHomeRedirect]. */
    fun onLauncherWindow(root: AccessibilityNodeInfo?) { if (active) step(root) }

    /** Presses the input's tile when it is on screen, otherwise the Inputs tab. */
    private fun step(root: AccessibilityNodeInfo?) {
        val target = pending ?: return
        if (root?.packageName?.toString() != LAUNCHER) return
        val tile = findTile(root, target.names)
        if (tile != null) {
            if (tile.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                Log.i(TAG, "pressed the ${tile.contentDescription} tile")
                settleUntil = SystemClock.elapsedRealtime() + 4_000L
                pending = null
                main.removeCallbacksAndMessages(null)
            }
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastTabClick < 600) return
        root.findAccessibilityNodeInfosByViewId(INPUTS_TAB_ID).firstOrNull()?.let {
            // Amazon's top tabs switch pages on focus; a click alone is ignored when another tab has focus.
            val focused = it.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            val clicked = it.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            lastTabClick = now
            Log.i(TAG, "Inputs tab: focus=$focused click=$clicked")
        }
    }

    /** Never leaves the viewer on Amazon's home: tell them, then go back to Vista. */
    private fun fail(app: Context, target: Target, reason: String) {
        Log.w(TAG, "HDMI ${target.port}: $reason")
        Toast.makeText(app, "Couldn't switch to HDMI ${target.port}. $reason", Toast.LENGTH_LONG).show()
        runCatching {
            app.startActivity(Intent(app, dev.drewett.vista.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
    }

    private fun findTile(root: AccessibilityNodeInfo, names: List<String>): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        var visited = 0
        while (queue.isNotEmpty() && visited++ < 600) {
            val node = queue.removeFirst()
            val desc = node.contentDescription?.toString()
            if (desc != null && node.isClickable && names.any { it.equals(desc, ignoreCase = true) }) return node
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
        }
        return null
    }
}
