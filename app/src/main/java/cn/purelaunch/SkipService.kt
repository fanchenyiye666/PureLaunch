package cn.purelaunch

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo as Node
import cn.purelaunch.Protection as P

class SkipService : AccessibilityService() {
    private val session = SkipWindow()
    private val handler = Handler(Looper.getMainLooper())
    private val scanTask = Runnable { runCatching { scan() }.onFailure { cancel() } }
    private var lastScan = 0L
    private var started = 0L
    private var splashWindow = -1
    private var failures = 0
    private val launchers by lazy {
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .map { it.activityInfo.packageName }.toSet()
    }
    private val guard by lazy { getSystemService(android.app.KeyguardManager::class.java) }
    private val screen by lazy { getSystemService(android.os.PowerManager::class.java) }

    override fun onServiceConnected() {
        P.init(this)
        P.bound = true
        P.authorized = true
        P.restoreAssist()
    }
    override fun onInterrupt() = cancel()
    override fun onUnbind(intent: Intent?): Boolean {
        cancel()
        P.bound = false
        return super.onUnbind(intent)
    }
    override fun onDestroy() {
        cancel()
        P.bound = false
        super.onDestroy()
    }
    private fun cancel() {
        handler.removeCallbacks(scanTask)
        session.stop()
    }
    private fun allowed(pkg: String) = P.assisting && pkg.isNotEmpty() && pkg != packageName &&
        pkg != "android" && !pkg.startsWith("com.android.") && pkg !in launchers &&
        pkg !in P.exceptions && !pkg.contains("permissioncontroller") && !pkg.contains("packageinstaller") &&
        screen.isInteractive && !guard.isKeyguardLocked

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (!P.assisting) { cancel(); return }
        val now = SystemClock.elapsedRealtime()
        var pkg = e.packageName?.toString().orEmpty()
        when (e.eventType) {
            AccessibilityEvent.TYPE_TOUCH_INTERACTION_START -> { cancel(); return }
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                if (pkg == session.app && !session.ownClick(now)) cancel()
                return
            }
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                if (e.windowChanges and (AccessibilityEvent.WINDOWS_CHANGE_ADDED or
                        AccessibilityEvent.WINDOWS_CHANGE_ACTIVE or AccessibilityEvent.WINDOWS_CHANGE_FOCUSED) == 0) return
                pkg = rootInActiveWindow?.packageName?.toString() ?: return
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (pkg != session.app) return
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> Unit
            else -> return
        }
        if (pkg != session.app) {
            handler.removeCallbacks(scanTask)
            session.enter(pkg, now)
            failures = 0
            started = now
            splashWindow = -1
            lastScan = 0
        }
        if (e.className?.contains("splash",true) == true) splashWindow = e.windowId
        if (!session.active(now) || !allowed(pkg)) return
        val next = lastScan + if (now-started < 2200) 32 else 95
        handler.removeCallbacks(scanTask)
        handler.postDelayed(scanTask, (next-now).coerceAtLeast(0))
    }

    private fun scan() {
        val now = SystemClock.elapsedRealtime()
        val pkg = session.app
        if (!session.active(now) || !allowed(pkg)) return
        lastScan = now
        val root = rootInActiveWindow
        if (root != null && root.packageName?.toString() == pkg && root.isVisibleToUser) inspect(root, pkg, now)
        if (session.active(now)) {
            val delay = when {
                session.ownClick(now) -> 65L
                now-started < 1600 -> 75L
                now-started < 4500 -> 165L
                else -> 460L
            }
            handler.postDelayed(scanTask, delay)
        }
    }

    private fun Node.id() = SkipPolicy.id(viewIdResourceName.orEmpty())
    private fun Node.label(): String {
        val t = text?.toString()?.trim().orEmpty()
        val desc = contentDescription?.toString()?.trim().orEmpty()
        return if (t.isEmpty() || (t.length <= 3 && t.all { it.isDigit() } && desc.isNotBlank())) desc else t
    }
    private fun Node.bounds() = Rect().also { getBoundsInScreen(it) }
    private data class Candidate(val source: Node, val target: Node, val label: String,
        val rect: Rect, val id: String, val canClick: Boolean)

    private fun inspect(root: Node, pkg: String, now: Long) {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        fun corner(b: Rect) = SkipPolicy.corner(b.left,b.top,b.right,b.bottom,width,height)
        val candidates = mutableListOf<Candidate>()
        var ad = false
        var splash = root.windowId == splashWindow
        var unsafe = false
        val from = SystemClock.uptimeMillis()
        val queue = ArrayDeque<Node>()
        queue.add(root)
        var count = 0
        while (queue.isNotEmpty() && ++count <= 320) {
            val n = queue.removeFirst()
            if (n.packageName?.toString() != pkg) continue
            if (n.isVisibleToUser && (n.isPassword || n.isEditable && n.isFocused)) return
            val id = n.id()
            val label = n.label()
            if (id.contains("splash")) splash = true
            if (n.isVisibleToUser && (SkipPolicy.hint(id) || label in adLabels)) ad = true
            if (n.isEditable && n.isVisibleToUser) unsafe = true
            if (n.isVisibleToUser && label.length <= 24 && SkipPolicy.plausible(label,id) && n.isEnabled && corner(n.bounds())) {
                var target = n
                for (level in 0..2) {
                    if (target.isClickable) break
                    val parent = target.parent ?: break
                    if (parent.packageName?.toString() != pkg || !parent.isVisibleToUser || !parent.isEnabled ||
                        !corner(parent.bounds()) || parent.label().let { it.isNotBlank() && it != label }) break
                    target = parent
                }
                val click = target.isClickable && target.actionList.any { it.id == Node.ACTION_CLICK }
                candidates.add(Candidate(n, if (click) target else n, label,
                    if (click) target.bounds() else n.bounds(), id + "_" + target.id(), click))
            }
            // Traverse a modal / newly drawn overlay before its underlying home feed.
            if (n.childCount > 120) continue
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.addFirst(it) }
            if (count % 12 == 0 && SystemClock.uptimeMillis() - from > 85) break
        }
        if (candidates.isEmpty()) { session.absent(now); return }
        val eligible = candidates.mapNotNull { c ->
            val score = SkipPolicy.confidence(c.label,c.id,ad,splash)
            val standard = c.rect.left > width/2 && c.rect.top < height/2
            if (score == 0 || (!standard && score < 3) || (unsafe && !(ad && score >= 3)) ||
                (!c.canClick && (!P.gestures || score < 3 || !ad))) null else c to score
        }.distinctBy { it.first.target }
        val (c,score) = eligible.maxByOrNull { (node,rank) ->
            rank + (if (node.canClick) 8 else 0) + (if (node.label.isNotEmpty()) 4 else 0)
        } ?: return
        if (eligible.any { (other,_) ->
            val a = c.rect
            val b = other.rect
            !(a.contains(b) || b.contains(a)) ||
                (other.canClick && c.canClick && other.target != c.target)
        }) return
        val current = rootInActiveWindow ?: return
        if (current.windowId != root.windowId || current.packageName?.toString() != pkg ||
            !c.source.refresh() || !c.target.refresh() || !c.target.isVisibleToUser || !c.target.isEnabled ||
            c.source.label() != c.label || c.target.bounds() != c.rect ||
            c.target.windowId != root.windowId || !allowed(pkg)) return
        val key = "${root.windowId}:${c.id}:${c.rect.centerX()/48}:${c.rect.centerY()/48}"
        val actionAt = SystemClock.elapsedRealtime()
        if (!session.accept(key,actionAt)) return
        fun accepted(mode: String) {
            P.clicks++
            P.lastAction = "$mode · 窗口出现后 ${actionAt-started} ms"
            P.save()
        }
        if (c.canClick && c.target.isClickable && c.target.performAction(Node.ACTION_CLICK)) {
            accepted("控件点击")
            return
        }
        val b = c.rect
        // No inferred coordinates. Require a fresh, small, visible, semantically identified control.
        if (P.gestures && ad && score >= 3 && b.width() >= 16*metrics.density &&
            b.height() >= 12*metrics.density && b.width() <= width*.30 && b.height() <= height*.08 &&
            c.source.refresh() && c.source.isVisibleToUser && c.source.bounds() == b &&
            c.source.label() == c.label && rootInActiveWindow?.windowId == root.windowId) {
            val path = Path().apply { moveTo(b.exactCenterX(),b.exactCenterY()) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path,0,40)).build()
            if (dispatchGesture(gesture,object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) { accepted("控件内点按") }
            },handler)) return
        }
        if (++failures >= 2) cancel()
    }
    private val adLabels = setOf("广告","广告剩余时间","摇一摇跳转","广告反馈","广告详情","Advertisement","Ad")
}
