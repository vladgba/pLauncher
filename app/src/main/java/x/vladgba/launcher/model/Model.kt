package x.vladgba.launcher.model

import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max

/**
 * Everything that lives on a home screen page.
 *
 * Pages form a 2D matrix: [pageX] is the column (left/right swipe),
 * [pageY] is the row (up/down swipe). [z] is the stacking order inside a page
 * — higher z is drawn on top and receives touches first.
 */
sealed class HomeItem(val id: Long) {
    var pageX = 0
    var pageY = 0
    var z = 0
}

/** Apps and folders snap to the icon grid. Several may share a cell (overlap). */
sealed class GridItem(id: Long) : HomeItem(id) {
    var cellX = 0
    var cellY = 0

    /**
     * Icon size in cells, Windows Phone style: 1 (normal), 1.5 or 2 (large).
     * The item is anchored at its top-left cell and covers [cellsCovered] cells each way.
     */
    var span = 1f
        set(value) { field = normalizeSpan(value) }

    val cellsCovered: Int get() = kotlin.math.ceil(span - 0.001f).toInt().coerceAtLeast(1)

    /** True if this item's area includes cell ([cx], [cy]). */
    fun covers(cx: Int, cy: Int) = cx in cellX until cellX + cellsCovered && cy in cellY until cellY + cellsCovered

    companion object {
        val SPANS = floatArrayOf(1f, 1.5f, 2f)
        fun normalizeSpan(v: Float): Float = SPANS.minByOrNull { abs(it - v) } ?: 1f
    }

    /** Transient: true while waiting for [WorkspaceModel.placeItems]. */
    var needsPlacement = false
}

/** A widget in the dock: fills [slots] neighbouring dock slots starting at [slot] (never crossing a dock page). */
class DockWidget(val id: Long, var appWidgetId: Int, val provider: String, var slot: Int, var slots: Int)

/** A folder inside the app drawer (separate from home screen folders). */
class DrawerFolder(val id: Long, var title: String, val apps: MutableList<String>)

class AppItem(id: Long, val component: String) : GridItem(id)

class FolderItem(id: Long, var title: String, val apps: MutableList<String>) : GridItem(id)

class ShortcutItem(id: Long, val pkg: String, val shortcutId: String, var label: String) : GridItem(id)

/**
 * Widgets ignore the grid: free position and size, stored in dp relative to the page content area.
 * [appWidgetId] is [NO_WIDGET_ID] for a placeholder: a widget from a backup that still has to be
 * re-created (widget ids belong to one install), drawn as "tap to restore".
 */
class WidgetItem(id: Long, var appWidgetId: Int, val provider: String) : HomeItem(id) {
    val needsRestore get() = appWidgetId == NO_WIDGET_ID

    companion object {
        const val NO_WIDGET_ID = -1
    }

    var x = 0f
    var y = 0f
    var w = 0f
    var h = 0f

    /** Fixed to the icon grid: position and size are whole cells. */
    var snap = false

    /** Remove spacing around this widget when hosted on the workspace. */
    var removePadding = false

    /**
     * Transient: position and size as fractions of the page, read from a backup.
     * Backups move between devices with different screens, so dp values alone don't fit.
     */
    var relative: FloatArray? = null

    /**
     * Converts [relative] (if any) to dp for a [pageWdp] × [pageHdp] page, keeping the
     * widget on the page, then snaps it to the [cols] × [rows] grid if it is grid-fixed.
     */
    fun fitToPage(pageWdp: Float, pageHdp: Float, cols: Int, rows: Int) {
        if (!usablePage(pageWdp, pageHdp)) return
        relative?.takeIf(::validRelative)?.let { (fx, fy, fw, fh) ->
            // Clamp fractions before multiplying so oversized finite inputs cannot overflow.
            w = fw.coerceAtMost(1f) * pageWdp
            h = fh.coerceAtMost(1f) * pageHdp
            x = fx.coerceAtMost(1f) * pageWdp
            y = fy.coerceAtMost(1f) * pageHdp
        }
        // Legacy backups retain dp where it fits, with the same bounds as scaled backups.
        w = (if (w.isFinite()) w else 100f).coerceIn(1f, pageWdp)
        h = (if (h.isFinite()) h else 100f).coerceIn(1f, pageHdp)
        x = (if (x.isFinite()) x else 0f).coerceIn(0f, pageWdp - w)
        y = (if (y.isFinite()) y else 0f).coerceIn(0f, pageHdp - h)
        relative = null
        if (snap) snapToGrid(pageWdp, pageHdp, cols, rows)
    }

    /**
     * Rounds position and size to whole cells of a [pageWdp] × [pageHdp] page
     * with [cols] × [rows] cells (at least one cell each way, kept on the page).
     * @return true if anything moved
     */
    fun snapToGrid(pageWdp: Float, pageHdp: Float, cols: Int, rows: Int): Boolean {
        if (!usablePage(pageWdp, pageHdp) || cols <= 0 || rows <= 0) return false
        val cw = pageWdp / cols
        val ch = pageHdp / rows
        val sw = Math.round(w / cw).coerceIn(1, cols)
        val sh = Math.round(h / ch).coerceIn(1, rows)
        val sx = Math.round(x / cw).coerceIn(0, cols - sw)
        val sy = Math.round(y / ch).coerceIn(0, rows - sh)
        val nx = sx * cw; val ny = sy * ch; val nw = sw * cw; val nh = sh * ch
        val changed = abs(nx - x) > 0.01f || abs(ny - y) > 0.01f || abs(nw - w) > 0.01f || abs(nh - h) > 0.01f
        x = nx; y = ny; w = nw; h = nh
        return changed
    }
}

class LauncherConfig {
    var columns = 5        // icon grid, horizontal cells
    var rows = 6           // icon grid, vertical cells
    var pagesX = 3         // page matrix width  (left/right swipe)
    var pagesY = 2         // page matrix height (up/down swipe)
    /** Cells of the page matrix that have no page (key = py * 1000 + px). Empty = full rectangle. */
    val holes = HashSet<Int>()
    fun pageExists(px: Int, py: Int) = px in 0 until pagesX && py in 0 until pagesY && (py * 1000 + px) !in holes
    /** Hidden pages exist but can't be swiped to; a redirect shows one in place of a neighbour page. */
    val hiddenPages = HashSet<Int>()
    /** Redirects: arriving from page [0] at cell [1] shows hidden page [2] (all keys = py * 1000 + px). */
    val redirects = ArrayList<IntArray>()
    fun isHidden(key: Int) = key in hiddenPages
    /** A page you can reach by plain swiping. */
    fun navExists(px: Int, py: Int) = pageExists(px, py) && (py * 1000 + px) !in hiddenPages
    var showLabels = true
    var hapticFeedback = true
    var labelShadow = true
    var labelShadowStrength = 4 // 1..5
    var iconScale = 100    // percent
    var labelSize = 12       // sp
    var labelPosition = "below" // below | overlay
    var edgePadding = 0      // dp, in addition to system insets
    var widgetCornerRadius = 0 // dp
    var indicatorOverlay = false // draw the page indicator over the icons instead of reserving space
    var indicatorStyle = "dots" // dots | numbers | hidden
    var indicatorSize = 6     // dp
    var dockEnabled = true
    var dockColumns = 5       // icons visible per dock page
    var dockPages = 3         // minimum number of swipeable dock pages
    var dockHeight = 72       // dp
    var newAppLocation = "home" // home | drawer
    var newAppPageX = 0 // 1-based column of the page that gets new apps; 0 = default page
    var newAppPageY = 0 // 1-based row; 0 = default page
    var homeX = 0          // default page: where Home returns to
    var folderColumns = 4  // folder popup grid
    var folderRows = 4     // rows visible before the folder scrolls
    var colorMode = "system" // system | day | night
    var layoutLocked = false // no moving, resizing, adding or removing items
    var homeAction = "none" // Home pressed on the default page: none | lock | notifications | quick_settings
    var homeY = 0
    var iconShape = "system" // original icon or a launcher mask
    var freeScroll = false // pages scroll as one big canvas, snapping to a page on release
    var diagonalSwipe = false // swipe diagonally to the page that touches only by a corner
    var snapNewWidgets = false // widgets added from the picker start fixed to the grid
    var searchBar = "top"      // app search overlay: bar at the top | bottom
    var searchMode = "big"     // app search overlay: big | compact
    var aggressiveMemory = false // drops icon resolution and clears caches when backgrounded
    var iconCompression = 1      // 1 (1x - full), 2 (2x downscale), 4 (4x downscale)
    var lazyIcons = true         // only load icons for apps placed on the home screen
    var colorDepth = "32"        // "32" (32-bit ARGB_8888), "16" (16-bit RGB_565), "4" (4-bit per channel)
    var softwareRendering = false // disables GPU Vulkan swapchain
    val effectiveCompression: Int get() = if (iconCompression > 1) iconCompression else if (aggressiveMemory) 2 else 1

    fun toJson(): JSONObject = JSONObject()
        .put("columns", columns).put("rows", rows)
        .put("pagesX", pagesX).put("pagesY", pagesY).put("holes", org.json.JSONArray(holes.sorted()))
        .put("hiddenPages", org.json.JSONArray(hiddenPages.sorted()))
        .put("redirects", org.json.JSONArray().apply { for (r in redirects) put(org.json.JSONArray(r.toList())) })
        .put("showLabels", showLabels).put("labelShadow", labelShadow).put("hapticFeedback", hapticFeedback)
        .put("labelShadowStrength", labelShadowStrength).put("iconScale", iconScale)
        .put("labelSize", labelSize).put("labelPosition", labelPosition)
        .put("edgePadding", edgePadding).put("widgetCornerRadius", widgetCornerRadius)
        .put("indicatorStyle", indicatorStyle).put("indicatorSize", indicatorSize)
        .put("dockEnabled", dockEnabled).put("dockColumns", dockColumns)
        .put("dockPages", dockPages).put("dockHeight", dockHeight)
        .put("newAppLocation", newAppLocation).put("newAppPageX", newAppPageX).put("newAppPageY", newAppPageY)
        .put("homeX", homeX).put("homeY", homeY)
        .put("folderColumns", folderColumns).put("folderRows", folderRows)
        .put("homeAction", homeAction).put("layoutLocked", layoutLocked).put("colorMode", colorMode)
        .put("iconShape", iconShape).put("snapNewWidgets", snapNewWidgets).put("diagonalSwipe", diagonalSwipe).put("freeScroll", freeScroll).put("indicatorOverlay", indicatorOverlay)
        .put("searchBar", searchBar).put("searchMode", searchMode)
        .put("aggressiveMemory", aggressiveMemory)
        .put("iconCompression", iconCompression)
        .put("lazyIcons", lazyIcons)
        .put("colorDepth", colorDepth)
        .put("softwareRendering", softwareRendering)

    fun readJson(o: JSONObject) {
        columns = o.optInt("columns", columns).coerceIn(MIN_GRID, MAX_GRID)
        rows = o.optInt("rows", rows).coerceIn(MIN_GRID, MAX_GRID)
        pagesX = o.optInt("pagesX", pagesX).coerceIn(1, MAX_PAGES)
        pagesY = o.optInt("pagesY", pagesY).coerceIn(1, MAX_PAGES)
        holes.clear()
        o.optJSONArray("holes")?.let { a -> for (i in 0 until a.length()) holes += a.optInt(i) }
        holes.removeAll { it % 1000 >= pagesX || it / 1000 >= pagesY }
        hiddenPages.clear(); redirects.clear()
        o.optJSONArray("hiddenPages")?.let { a -> for (i in 0 until a.length()) hiddenPages += a.optInt(i) }
        o.optJSONArray("redirects")?.let { a ->
            for (i in 0 until a.length()) {
                val r = a.optJSONArray(i) ?: continue
                if (r.length() == 3) redirects += intArrayOf(r.optInt(0), r.optInt(1), r.optInt(2))
            }
        }
        showLabels = o.optBoolean("showLabels", showLabels)
        hapticFeedback = o.optBoolean("hapticFeedback", hapticFeedback)
        labelShadow = o.optBoolean("labelShadow", labelShadow)
        labelShadowStrength = o.optInt("labelShadowStrength", labelShadowStrength).coerceIn(1, 5)
        iconScale = o.optInt("iconScale", iconScale).coerceIn(50, 150)
        labelSize = o.optInt("labelSize", labelSize).coerceIn(8, 24)
        labelPosition = o.optString("labelPosition", labelPosition).takeIf { it in listOf("below", "overlay") } ?: "below"
        edgePadding = o.optInt("edgePadding", edgePadding).coerceIn(0, 48)
        widgetCornerRadius = o.optInt("widgetCornerRadius", widgetCornerRadius).coerceIn(0, 48)
        indicatorStyle = o.optString("indicatorStyle", indicatorStyle).takeIf { it in listOf("dots", "numbers", "hidden") } ?: "dots"
        indicatorSize = o.optInt("indicatorSize", indicatorSize).coerceIn(4, 16)
        dockEnabled = o.optBoolean("dockEnabled", dockEnabled)
        dockColumns = o.optInt("dockColumns", dockColumns).coerceIn(3, 10)
        dockPages = o.optInt("dockPages", dockPages).coerceIn(1, MAX_PAGES)
        dockHeight = o.optInt("dockHeight", dockHeight).coerceIn(48, 160)
        newAppPageX = o.optInt("newAppPageX", 0).coerceIn(0, MAX_PAGES)
        newAppPageY = o.optInt("newAppPageY", 0).coerceIn(0, MAX_PAGES)
        newAppLocation = o.optString("newAppLocation", newAppLocation).takeIf { it in listOf("home", "drawer") } ?: "home"
        folderColumns = o.optInt("folderColumns", folderColumns).coerceIn(MIN_FOLDER_GRID, MAX_FOLDER_GRID)
        folderRows = o.optInt("folderRows", folderRows).coerceIn(MIN_FOLDER_GRID, MAX_FOLDER_GRID)
        homeAction = o.optString("homeAction", homeAction)
        layoutLocked = o.optBoolean("layoutLocked", layoutLocked)
        colorMode = o.optString("colorMode", colorMode)
        iconShape = o.optString("iconShape", iconShape).takeIf { it in ICON_SHAPES } ?: "system"
        snapNewWidgets = o.optBoolean("snapNewWidgets", snapNewWidgets)
        diagonalSwipe = o.optBoolean("diagonalSwipe", diagonalSwipe)
        freeScroll = o.optBoolean("freeScroll", freeScroll)
        indicatorOverlay = o.optBoolean("indicatorOverlay", indicatorOverlay)
        searchBar = o.optString("searchBar", searchBar).takeIf { it in SEARCH_BARS } ?: "top"
        searchMode = o.optString("searchMode", searchMode).takeIf { it in SEARCH_MODES } ?: "big"
        aggressiveMemory = o.optBoolean("aggressiveMemory", aggressiveMemory)
        iconCompression = o.optInt("iconCompression", iconCompression).takeIf { it in ICON_COMPRESSIONS } ?: 1
        lazyIcons = o.optBoolean("lazyIcons", lazyIcons)
        colorDepth = o.optString("colorDepth", colorDepth).takeIf { it in COLOR_DEPTHS } ?: "32"
        softwareRendering = o.optBoolean("softwareRendering", softwareRendering)
        homeX = o.optInt("homeX", homeX).coerceIn(0, pagesX - 1)
        homeY = o.optInt("homeY", homeY).coerceIn(0, pagesY - 1)
        if (!navExists(homeX, homeY)) firstPage()?.let { homeX = it.first; homeY = it.second }
    }

    /** First existing page, row by row (a layout always keeps at least one). */
    fun firstPage(): Pair<Int, Int>? {
        for (y in 0 until pagesY) for (x in 0 until pagesX) if (navExists(x, y)) return Pair(x, y)
        return null
    }

    companion object {
        const val MIN_GRID = 2
        const val MAX_GRID = 14
        const val MAX_PAGES = 12
        const val MIN_FOLDER_GRID = 1
        const val MAX_FOLDER_GRID = 8
        val ICON_SHAPES = listOf("system", "square", "rounded", "round", "squircle",
            "flower", "teardrop", "pebble", "vessel", "pentagon", "hexagon",
            "heptagon", "octagon")
        val SEARCH_BARS = listOf("top", "bottom")
        val SEARCH_MODES = listOf("big", "compact")
        val ICON_COMPRESSIONS = listOf(1, 2, 4)
        val COLOR_DEPTHS = listOf("32", "16", "4")
    }
}

class WorkspaceModel {
    val config = LauncherConfig()
    val items = mutableListOf<HomeItem>()
    private var nextId = 1L

    fun newId() = nextId++

    /**
     * Swipe actions per app, keyed by component then direction (up/right/down/left).
     * Keyed by component (not item) so they survive moving the app in/out of folders.
     * Values: "app:<component>", "shortcut:<package>|<shortcut id>", "sys:<HomeAction key>".
     */
    val gestures = HashMap<String, HashMap<String, String>>()

    /** Components hidden from home and dock, available in the app drawer. */
    val hidden = HashSet<String>()
    /** Apps intentionally kept in the drawer instead of being placed on home pages. */
    val drawerOnly = HashSet<String>()
    /** Grid items (apps, folders, shortcuts) pinned to the dock, ordered across horizontally scrollable pages. */
    val dockItems = ArrayList<GridItem?>()
    /** Widgets pinned to the dock; their slots hold no dock items. */
    val dockWidgets = ArrayList<DockWidget>()
    /** Folders shown in the app drawer. */
    val drawerFolders = ArrayList<DrawerFolder>()

    /** Per-app label override (component → text). */
    val customLabels = HashMap<String, String>()
    /** Per-app icon override: "file:<name in files/custom_icons>" or "app:<component whose icon to use>". */
    val customIcons = HashMap<String, String>()

    fun gesture(component: String, dir: String): String? = gestures[component]?.get(dir)

    fun setGesture(component: String, dir: String, spec: String?) {
        if (spec == null) {
            gestures[component]?.remove(dir)
            if (gestures[component]?.isEmpty() == true) gestures.remove(component)
        } else {
            gestures.getOrPut(component) { HashMap() }[dir] = spec
        }
    }

    private fun shiftPageKeys(by: Int) {
        val c = config
        val h = c.hiddenPages.map { it + by }
        c.hiddenPages.clear(); c.hiddenPages += h
        for (r in c.redirects) { r[0] += by; r[1] += by; r[2] += by }
    }

    /** Adds a column of (empty) page slots on the left: every page moves one column right. */
    fun insertColumnLeft() {
        val c = config
        c.pagesX++
        val old = c.holes.map { it + 1 }
        c.holes.clear(); c.holes += old
        for (y in 0 until c.pagesY) c.holes += y * 1000
        for (i in items) i.pageX++
        shiftPageKeys(1)
        c.homeX++
        if (c.newAppPageX > 0) c.newAppPageX++
    }

    /** Adds a row of (empty) page slots on top: every page moves one row down. */
    fun insertRowTop() {
        val c = config
        c.pagesY++
        val old = c.holes.map { it + 1000 }
        c.holes.clear(); c.holes += old
        for (x in 0 until c.pagesX) c.holes += x
        for (i in items) i.pageY++
        shiftPageKeys(1000)
        c.homeY++
        if (c.newAppPageY > 0) c.newAppPageY++
    }

    /** True if page ([px], [py]) can be removed: it exists, is empty, isn't the last one. */
    fun canRemovePage(px: Int, py: Int): Boolean {
        val c = config
        if (!c.navExists(px, py) || itemsOn(px, py).isNotEmpty()) return false
        var n = 0
        for (y in 0 until c.pagesY) for (x in 0 until c.pagesX) if (c.navExists(x, y)) n++
        return n > 1
    }

    /**
     * Creates a hidden page (in a new bottom row) that replaces page [tKey] when you arrive at it
     * from page [sKey]. Returns false if that rule already exists or the matrix is full.
     */
    fun addHiddenPage(sKey: Int, tKey: Int): Boolean {
        val c = config
        if (c.redirects.any { it[0] == sKey && it[1] == tKey } || c.pagesY >= LauncherConfig.MAX_PAGES) return false
        val y = c.pagesY
        c.pagesY++
        for (x in 1 until c.pagesX) c.holes += y * 1000 + x
        val h = y * 1000
        c.hiddenPages += h
        c.redirects += intArrayOf(sKey, tKey, h)
        return true
    }

    fun canRemoveHiddenPage(key: Int) = key in config.hiddenPages && itemsOn(key % 1000, key / 1000).isEmpty()

    fun removeHiddenPage(key: Int) {
        val c = config
        if (!canRemoveHiddenPage(key)) return
        c.hiddenPages.remove(key)
        c.redirects.removeAll { it[2] == key }
        c.holes += key
        while (c.pagesY > 1 && (0 until c.pagesX).none { c.pageExists(it, c.pagesY - 1) }) {
            c.pagesY--; c.holes.removeAll { it / 1000 >= c.pagesY }
        }
    }

    /** Removes an empty page (leaves a hole) and trims fully empty trailing columns / rows. */
    fun removePage(px: Int, py: Int) {
        val c = config
        if (!canRemovePage(px, py)) return
        c.holes += py * 1000 + px
        while (c.pagesX > 1 && (0 until c.pagesY).none { c.pageExists(c.pagesX - 1, it) }) {
            c.pagesX--; c.holes.removeAll { it % 1000 >= c.pagesX }
        }
        while (c.pagesY > 1 && (0 until c.pagesX).none { c.pageExists(it, c.pagesY - 1) }) {
            c.pagesY--; c.holes.removeAll { it / 1000 >= c.pagesY }
        }
        if (!c.pageExists(c.homeX, c.homeY)) c.firstPage()?.let { c.homeX = it.first; c.homeY = it.second }
    }

    fun itemsOn(px: Int, py: Int) = items.filter { it.pageX == px && it.pageY == py }

    fun topZ(px: Int, py: Int) = itemsOn(px, py).maxOfOrNull { it.z } ?: 0
    fun bottomZ(px: Int, py: Int) = itemsOn(px, py).minOfOrNull { it.z } ?: 0

    fun bringToFront(item: HomeItem) {
        item.z = topZ(item.pageX, item.pageY) + 1
    }

    fun sendToBack(item: HomeItem) {
        item.z = bottomZ(item.pageX, item.pageY) - 1
    }

    fun widgets() = items.filterIsInstance<WidgetItem>()
    fun folders() = items.filterIsInstance<FolderItem>()

    fun allPlacedComponents(): Set<String> {
        val set = HashSet<String>()
        for (item in items) {
            when (item) {
                is AppItem -> set.add(item.component)
                is FolderItem -> set.addAll(item.apps)
                else -> {}
            }
        }
        set.addAll(customIcons.keys)
        for (d in dockItems) {
            when (d) {
                is AppItem -> set.add(d.component)
                is FolderItem -> set.addAll(d.apps)
                else -> {}
            }
        }
        return set
    }

    /** Topmost folder whose area (large folders cover several cells) includes the cell. */
    fun folderAt(px: Int, py: Int, cx: Int, cy: Int): FolderItem? = items
        .filterIsInstance<FolderItem>()
        .filter { it.pageX == px && it.pageY == py && it.covers(cx, cy) }
        .maxByOrNull { it.z }

    /** Re-fits grid-fixed widgets after the grid or page size changed. */
    fun snapWidgets(pageWdp: Float, pageHdp: Float): Boolean {
        var changed = false
        for (w in widgets()) if (w.snap && w.snapToGrid(pageWdp, pageHdp, config.columns, config.rows)) changed = true
        return changed
    }

    /**
     * Makes the home pages match the supplied installed components: removes
     * unavailable apps and adds missing ones to free cells. Dock and hidden
     * components are excluded by the caller.
     *
     * @param installed components sorted in the order new apps should be placed
     * @return true if anything changed
     */
    fun syncApps(installed: List<String>, pageWdp: Float, pageHdp: Float): Boolean {
        val installedSet = installed.toHashSet()
        var changed = false

        // Drop uninstalled apps and duplicates.
        val seen = HashSet<String>()
        val it = items.iterator()
        while (it.hasNext()) {
            val item = it.next()
            if (item is AppItem && (item.component !in installedSet || !seen.add(item.component))) {
                it.remove(); changed = true
            }
        }
        for (f in folders()) {
            val before = f.apps.size
            f.apps.removeAll { c -> c !in installedSet || !seen.add(c) }
            if (f.apps.size != before) changed = true
            if (f.apps.isEmpty()) { items.remove(f); changed = true }
        }

        // Add apps that are not on the home screen yet.
        for (c in installed) {
            if (c !in seen) {
                items += AppItem(newId(), c).apply { needsPlacement = true }
                seen += c
                changed = true
            }
        }

        if (normalize(pageWdp, pageHdp)) changed = true
        return changed
    }

    /**
     * Repairs items left outside the grid / page matrix (e.g. after the user
     * shrinks the grid) and places everything flagged [GridItem.needsPlacement].
     */
    fun normalize(pageWdp: Float, pageHdp: Float): Boolean {
        val c = config
        var changed = false
        // Default page must stay inside the page matrix if it shrank.
        c.holes.removeAll { it % 1000 >= c.pagesX || it / 1000 >= c.pagesY }
        if (c.firstPage() == null) { c.holes.clear(); c.hiddenPages.clear(); c.redirects.clear(); changed = true }
        c.hiddenPages.removeAll { !c.pageExists(it % 1000, it / 1000) }
        c.redirects.removeAll { !c.pageExists(it[0] % 1000, it[0] / 1000) || it[2] !in c.hiddenPages }
        var hx = c.homeX.coerceIn(0, c.pagesX - 1)
        var hy = c.homeY.coerceIn(0, c.pagesY - 1)
        if (!c.navExists(hx, hy)) c.firstPage()?.let { hx = it.first; hy = it.second }
        if (hx != c.homeX || hy != c.homeY) { c.homeX = hx; c.homeY = hy; changed = true }
        for (item in items) {
            when (item) {
                is GridItem -> if (!c.pageExists(item.pageX, item.pageY) ||
                    item.cellX !in 0 until c.columns || item.cellY !in 0 until c.rows
                ) item.needsPlacement = true

                is WidgetItem -> {
                    var px = item.pageX.coerceIn(0, c.pagesX - 1)
                    var py = item.pageY.coerceIn(0, c.pagesY - 1)
                    if (!c.pageExists(px, py)) { px = hx; py = hy }
                    if (px != item.pageX || py != item.pageY) {
                        item.pageX = px; item.pageY = py; changed = true
                    }
                }
            }
        }
        val pending = items.filterIsInstance<GridItem>().filter { it.needsPlacement }
        if (pending.isNotEmpty()) {
            // New/orphaned apps go to the default (home) page first, then wrap onward.
            val tx = if (c.newAppPageX > 0 && c.newAppPageY > 0 && c.pageExists(c.newAppPageX - 1, c.newAppPageY - 1))
                c.newAppPageX - 1 else c.homeX
            val ty = if (tx != c.homeX || (c.newAppPageX > 0 && c.newAppPageY > 0 && c.pageExists(c.newAppPageX - 1, c.newAppPageY - 1)))
                c.newAppPageY - 1 else c.homeY
            placeItems(pending, pageWdp, pageHdp, tx, ty)
            changed = true
        }
        return changed
    }

    /**
     * Puts each item into the first free cell of page ([startX], [startY]);
     * when that page is full, of the nearest page to it that has room. A cell is busy if an
     * app/folder sits in it or a widget covers its centre. When everything is
     * full a new column of pages is added, so no app is ever left off the home screen.
     */
    fun placeItems(
        toPlace: List<GridItem>, pageWdp: Float, pageHdp: Float,
        startX: Int = 0, startY: Int = 0,
    ) {
        val c = config
        val pendingIds = toPlace.map { it.id }.toHashSet()
        val occupancy = HashMap<Int, BooleanArray>()

        fun grid(px: Int, py: Int): BooleanArray = occupancy.getOrPut(py * 1000 + px) {
            val g = BooleanArray(c.columns * c.rows)
            val cw = if (pageWdp > 0) pageWdp / c.columns else 1f
            val ch = if (pageHdp > 0) pageHdp / c.rows else 1f
            for (item in itemsOn(px, py)) {
                when (item) {
                    is GridItem -> if (item.id !in pendingIds) {
                        // Large icons block every cell they cover.
                        for (cy in item.cellY until item.cellY + item.cellsCovered)
                            for (cx in item.cellX until item.cellX + item.cellsCovered)
                                if (cx in 0 until c.columns && cy in 0 until c.rows) g[cy * c.columns + cx] = true
                    }

                    is WidgetItem -> for (cy in 0 until c.rows) for (cx in 0 until c.columns) {
                        val mx = (cx + 0.5f) * cw
                        val my = (cy + 0.5f) * ch
                        if (mx >= item.x && mx < item.x + item.w && my >= item.y && my < item.y + item.h)
                            g[cy * c.columns + cx] = true
                    }
                }
            }
            g
        }

        for (item in toPlace) {
            var placed = false
            while (!placed) {
                // Start page first, then the nearest pages around it (ties: row by row),
                // so a full start page never sends apps back to page (1,1).
                val sx = startX.coerceIn(0, c.pagesX - 1)
                val sy = startY.coerceIn(0, c.pagesY - 1)
                val order = (0 until c.pagesX * c.pagesY).filter { c.navExists(it % c.pagesX, it / c.pagesX) }.sortedWith(
                    compareBy({ abs(it % c.pagesX - sx) + abs(it / c.pagesX - sy) }, { it })
                )
                search@ for (l in order) {
                    val px = l % c.pagesX
                    val py = l / c.pagesX
                    val g = grid(px, py)
                    val idx = g.indexOfFirst { !it }
                    if (idx >= 0) {
                        g[idx] = true
                        item.pageX = px; item.pageY = py
                        item.cellX = idx % c.columns; item.cellY = idx / c.columns
                        item.z = topZ(px, py) + 1
                        item.needsPlacement = false
                        placed = true
                        break@search
                    }
                }
                if (!placed) {
                    // out of room: grow the page matrix by a column
                    c.pagesX++
                }
            }
        }
    }

    // ---------------------------------------------------------------- JSON

    /**
     * @param pageWdp,pageHdp page content size; when given (backups), widgets also get their
     * geometry as page fractions ("rel") so they can be scaled to another device's screen.
     */
    private fun itemToJson(item: HomeItem, withRel: Boolean, pageWdp: Float, pageHdp: Float): JSONObject {
        val o = JSONObject()
            .put("id", item.id).put("px", item.pageX).put("py", item.pageY).put("z", item.z)
        when (item) {
            is AppItem -> o.put("type", "app").put("component", item.component)
                .put("cx", item.cellX).put("cy", item.cellY).put("span", item.span.toDouble())

            is FolderItem -> o.put("type", "folder").put("title", item.title)
                .put("apps", JSONArray(item.apps))
                .put("cx", item.cellX).put("cy", item.cellY).put("span", item.span.toDouble())

            is ShortcutItem -> o.put("type", "shortcut").put("pkg", item.pkg)
                .put("shortcutId", item.shortcutId).put("label", item.label)
                .put("cx", item.cellX).put("cy", item.cellY).put("span", item.span.toDouble())

            is WidgetItem -> o.put("type", "widget").put("widgetId", item.appWidgetId)
                .put("provider", item.provider)
                .put("x", item.x.toDouble()).put("y", item.y.toDouble())
                .put("w", item.w.toDouble()).put("h", item.h.toDouble())
                .put("snap", item.snap)
                .put("removePadding", item.removePadding)
                .apply {
                    if (withRel) put("rel", JSONArray().put(item.x.toDouble() / pageWdp)
                        .put(item.y.toDouble() / pageHdp).put(item.w.toDouble() / pageWdp)
                        .put(item.h.toDouble() / pageHdp))
                }
        }
        return o
    }

    fun toJson(pageWdp: Float = 0f, pageHdp: Float = 0f): JSONObject {
        val withRel = usablePage(pageWdp, pageHdp)
        val arr = JSONArray()
        for (item in items) arr.put(itemToJson(item, withRel, pageWdp, pageHdp))
        val dockArr = JSONArray()
        for (d in dockItems) {
            if (d == null) dockArr.put(JSONObject.NULL)
            else dockArr.put(itemToJson(d, false, 0f, 0f))
        }
        return JSONObject().put("version", 1).put("nextId", nextId)
            .put("config", config.toJson()).put("items", arr)
            .put("hidden", JSONArray(hidden.sorted()))
            .put("drawerOnly", JSONArray(drawerOnly.sorted()))
            .put("dockItems", dockArr)
            .put("drawerFolders", JSONArray().apply {
                for (f in drawerFolders) put(JSONObject().put("id", f.id).put("title", f.title).put("apps", JSONArray(f.apps)))
            })
            .put("dockWidgets", JSONArray().apply {
                for (w in dockWidgets) put(JSONObject().put("id", w.id).put("widgetId", w.appWidgetId)
                    .put("provider", w.provider).put("slot", w.slot).put("slots", w.slots))
            })
            .put("customLabels", JSONObject(customLabels as Map<*, *>))
            .put("customIcons", JSONObject(customIcons as Map<*, *>))
            .put("gestures", JSONObject().apply {
                for ((c, dirs) in gestures) put(c, JSONObject(dirs as Map<*, *>))
            })
    }

    companion object {
        private fun itemFromJson(o: JSONObject): HomeItem? {
            val id = o.getLong("id")
            val item: HomeItem = when (o.optString("type")) {
                "app" -> AppItem(id, o.getString("component")).apply {
                    cellX = o.optInt("cx"); cellY = o.optInt("cy"); span = o.optDouble("span", 1.0).toFloat()
                }
                "folder" -> {
                    val a = o.optJSONArray("apps") ?: JSONArray()
                    FolderItem(id, o.optString("title", "Folder"),
                        MutableList(a.length()) { a.getString(it) }).apply {
                        cellX = o.optInt("cx"); cellY = o.optInt("cy"); span = o.optDouble("span", 1.0).toFloat()
                    }
                }
                "shortcut" -> ShortcutItem(id, o.getString("pkg"), o.getString("shortcutId"), o.optString("label", "")).apply {
                    cellX = o.optInt("cx"); cellY = o.optInt("cy"); span = o.optDouble("span", 1.0).toFloat()
                }
                "widget" -> WidgetItem(id, o.getInt("widgetId"), o.optString("provider")).apply {
                    x = o.optDouble("x", 0.0).toFloat().takeIf { it.isFinite() } ?: 0f
                    y = o.optDouble("y", 0.0).toFloat().takeIf { it.isFinite() } ?: 0f
                    w = o.optDouble("w", 120.0).toFloat().takeIf { it.isFinite() } ?: 120f
                    h = o.optDouble("h", 80.0).toFloat().takeIf { it.isFinite() } ?: 80f
                    snap = o.optBoolean("snap", false)
                    removePadding = o.optBoolean("removePadding", false)
                    o.optJSONArray("rel")?.takeIf { it.length() == 4 }?.let { r ->
                        val rf = FloatArray(4) { j -> r.optDouble(j, Double.NaN).toFloat() }
                        if (validRelative(rf)) relative = rf
                    }
                }
                else -> return null
            }
            item.pageX = o.optInt("px"); item.pageY = o.optInt("py"); item.z = o.optInt("z")
            return item
        }

        fun fromJson(root: JSONObject): WorkspaceModel {
            val m = WorkspaceModel()
            root.optJSONObject("config")?.let { m.config.readJson(it) }
            root.optJSONArray("hidden")?.let { h -> for (i in 0 until h.length()) m.hidden += h.getString(i) }
            root.optJSONArray("drawerOnly")?.let { d -> for (i in 0 until d.length()) m.drawerOnly += d.getString(i) }
            val dockArr = root.optJSONArray("dockItems")
            if (dockArr != null) {
                for (i in 0 until dockArr.length()) {
                    val o = dockArr.optJSONObject(i)
                    m.dockItems += if (o == null) null else itemFromJson(o) as? GridItem
                }
            } else {
                val legacyFolders = HashMap<Long, FolderItem>()
                root.optJSONArray("dockFolders")?.let { df ->
                    for (i in 0 until df.length()) {
                        val o = df.getJSONObject(i)
                        val apps = ArrayList<String>()
                        o.optJSONArray("apps")?.let { a -> for (j in 0 until a.length()) apps += a.getString(j) }
                        val f = FolderItem(o.getLong("id"), o.optString("title", "Folder"), apps)
                        legacyFolders[f.id] = f
                    }
                }
                root.optJSONArray("dock")?.let { d ->
                    for (i in 0 until d.length()) {
                        val entry = d.getString(i)
                        m.dockItems += when {
                            entry.isEmpty() -> null
                            entry.startsWith("folder:") -> entry.removePrefix("folder:").toLongOrNull()?.let { legacyFolders[it] }
                            else -> AppItem(m.newId(), entry)
                        }
                    }
                }
            }
            root.optJSONArray("drawerFolders")?.let { a ->
                for (i in 0 until a.length()) {
                    val o = a.optJSONObject(i) ?: continue
                    val apps = ArrayList<String>()
                    o.optJSONArray("apps")?.let { x -> for (j in 0 until x.length()) apps += x.getString(j) }
                    m.drawerFolders += DrawerFolder(o.optLong("id"), o.optString("title", "Folder"), apps)
                }
            }
            root.optJSONArray("dockWidgets")?.let { a ->
                for (i in 0 until a.length()) {
                    val o = a.optJSONObject(i) ?: continue
                    m.dockWidgets += DockWidget(o.optLong("id"), o.optInt("widgetId", -1), o.optString("provider"),
                        o.optInt("slot").coerceAtLeast(0), o.optInt("slots", 1).coerceAtLeast(1))
                }
            }
            root.optJSONObject("customLabels")?.let { o -> for (k in o.keys()) m.customLabels[k] = o.getString(k) }
            root.optJSONObject("customIcons")?.let { o -> for (k in o.keys()) m.customIcons[k] = o.getString(k) }
            root.optJSONObject("gestures")?.let { g ->
                for (c in g.keys()) {
                    val dirs = g.optJSONObject(c) ?: continue
                    val map = HashMap<String, String>()
                    for (d in dirs.keys()) map[d] = dirs.getString(d)
                    if (map.isNotEmpty()) m.gestures[c] = map
                }
            }
            val arr = root.optJSONArray("items") ?: JSONArray()
            for (i in 0 until arr.length()) {
                itemFromJson(arr.getJSONObject(i))?.let { m.items += it }
            }
            val maxItemId = maxOf(m.items.maxOfOrNull { it.id } ?: 0L, m.dockItems.filterNotNull().maxOfOrNull { it.id } ?: 0L,
                maxOf(m.dockWidgets.maxOfOrNull { it.id } ?: 0L, m.drawerFolders.maxOfOrNull { it.id } ?: 0L))
            m.nextId = max(root.optLong("nextId", 1L), maxItemId + 1)
            return m
        }
    }
}

private fun usablePage(width: Float, height: Float) =
    width.isFinite() && height.isFinite() && width >= 1f && height >= 1f

private fun validRelative(r: FloatArray) = r.size == 4 &&
    r.all { it.isFinite() && it >= 0f } && r[2] > 0f && r[3] > 0f

private fun JSONObject.finiteFloat(key: String, fallback: Float) =
    optDouble(key, fallback.toDouble()).toFloat().takeIf { it.isFinite() } ?: fallback
