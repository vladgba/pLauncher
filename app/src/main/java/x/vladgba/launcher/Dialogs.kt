package x.vladgba.launcher

import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.drawable.Drawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.EditText
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import x.vladgba.launcher.model.FolderItem
import x.vladgba.launcher.model.LauncherConfig
import x.vladgba.launcher.model.PackageGroups
import x.vladgba.launcher.ui.AppIconView
import x.vladgba.launcher.ui.Palette
import x.vladgba.launcher.ui.dp
import x.vladgba.launcher.ui.dpi
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** All dialogs, built in code (the project has no layout XML or support libraries). */
object Dialogs {

    private fun builder(ctx: Context) = AlertDialog.Builder(Palette.ui(ctx), Palette.dialogTheme)

    private fun textColor(ctx: Context): Int {
        val tv = TypedValue()
        ctx.theme.resolveAttribute(android.R.attr.textColorPrimary, tv, true)
        return if (tv.resourceId != 0) ctx.getColor(tv.resourceId) else tv.data
    }

    // ------------------------------------------------------------ settings

    fun settings(a: LauncherActivity, cfg: LauncherConfig, onApply: () -> Unit) {
        val b = builder(a)
        val ctx = b.context
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(a.dpi(24f), a.dpi(12f), a.dpi(24f), 0)
        }

        // Horizontal sliders: label + current value on one line, SeekBar below.
        class Slider(val bar: SeekBar, val min: Int) { val value get() = bar.progress + min }

        fun picker(label: String, min: Int, max: Int, value: Int): Slider {
            val head = LinearLayout(ctx).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, a.dpi(10f), 0, 0)
            }
            head.addView(TextView(ctx).apply { text = label; textSize = 15f },
                LinearLayout.LayoutParams(0, -2, 1f))
            val valueText = TextView(ctx).apply { textSize = 15f; text = value.coerceIn(min, max).toString() }
            head.addView(valueText)
            val bar = SeekBar(ctx).apply {
                this.max = max - min
                progress = value.coerceIn(min, max) - min
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                        valueText.text = (p + min).toString()
                    }
                    override fun onStartTrackingTouch(sb: SeekBar) {}
                    override fun onStopTrackingTouch(sb: SeekBar) {}
                })
            }
            col.addView(head)
            col.addView(bar, LinearLayout.LayoutParams(-1, -2))
            return Slider(bar, min)
        }

        val cols = picker(a.getString(R.string.i18n_grid_columns), LauncherConfig.MIN_GRID, LauncherConfig.MAX_GRID, cfg.columns)
        val rows = picker(a.getString(R.string.i18n_grid_rows), LauncherConfig.MIN_GRID, LauncherConfig.MAX_GRID, cfg.rows)
        val px = picker(a.getString(R.string.i18n_pages_horizontally), 1, LauncherConfig.MAX_PAGES, cfg.pagesX)
        val py = picker(a.getString(R.string.i18n_pages_vertically), 1, LauncherConfig.MAX_PAGES, cfg.pagesY)
        val scale = picker(a.getString(R.string.i18n_icon_size), 50, 150, cfg.iconScale)
        val labelSize = picker(a.getString(R.string.i18n_icon_label_size_sp), 8, 24, cfg.labelSize)
        val edgePadding = picker(a.getString(R.string.i18n_home_screen_edge_padding_dp), 0, 48, cfg.edgePadding)
        val cornerRadius = picker(a.getString(R.string.i18n_widget_corner_radius_dp), 0, 48, cfg.widgetCornerRadius)
        val indicatorSize = picker(a.getString(R.string.i18n_page_indicator_size_dp), 4, 16, cfg.indicatorSize)
        val dockColumns = picker(a.getString(R.string.i18n_dock_icons_per_page), 3, 10, cfg.dockColumns)
        val dockPages = picker(a.getString(R.string.i18n_dock_pages), 1, LauncherConfig.MAX_PAGES, cfg.dockPages)
        val dockHeight = picker(a.getString(R.string.i18n_dock_height_dp), 48, 160, cfg.dockHeight)
        val fcols = picker(a.getString(R.string.i18n_folder_columns), LauncherConfig.MIN_FOLDER_GRID, LauncherConfig.MAX_FOLDER_GRID, cfg.folderColumns)
        val frows = picker(a.getString(R.string.i18n_folder_rows_then_scroll), LauncherConfig.MIN_FOLDER_GRID, LauncherConfig.MAX_FOLDER_GRID, cfg.folderRows)
        val labels = CheckBox(ctx).apply { text = a.getString(R.string.i18n_show_app_labels); isChecked = cfg.showLabels }
        col.addView(labels)
        val haptics = CheckBox(ctx).apply { text = a.getString(R.string.haptic_feedback); isChecked = cfg.hapticFeedback }
        col.addView(haptics)
        val labelShadow = CheckBox(ctx).apply { text = a.getString(R.string.i18n_shadow_behind_app_labels); isChecked = cfg.labelShadow }
        col.addView(labelShadow)
        val shadowStrength = picker(a.getString(R.string.i18n_label_shadow_strength), 1, 5, cfg.labelShadowStrength)
        shadowStrength.bar.isEnabled = labelShadow.isChecked
        labelShadow.setOnCheckedChangeListener { _, checked -> shadowStrength.bar.isEnabled = checked }
        val dockEnabled = CheckBox(ctx).apply { text = a.getString(R.string.i18n_show_dock); isChecked = cfg.dockEnabled }
        col.addView(dockEnabled)
        val snapWidgets = CheckBox(ctx).apply {
            text = a.getString(R.string.i18n_fix_new_widgets_to_grid); isChecked = cfg.snapNewWidgets
        }
        col.addView(snapWidgets)
        val diagonal = CheckBox(ctx).apply {
            text = a.getString(R.string.i18n_diagonal_swipe_x_y_between_pages_touching_at_corners); isChecked = cfg.diagonalSwipe
        }
        col.addView(diagonal)
        val freeScroll = CheckBox(ctx).apply {
            text = a.getString(R.string.i18n_free_scrolling_all_pages_as_one_big_canvas_snapping_to_a_page_on_release); isChecked = cfg.freeScroll
        }
        col.addView(freeScroll)
        val aggressiveMemory = CheckBox(ctx).apply {
            text = a.getString(R.string.i18n_aggressive_ram_optimization); isChecked = cfg.aggressiveMemory
        }
        col.addView(aggressiveMemory)
        val lazyIcons = CheckBox(ctx).apply {
            text = a.getString(R.string.i18n_lazy_icon_loading_home_screen_only); isChecked = cfg.lazyIcons
        }
        col.addView(lazyIcons)
        val softwareRendering = CheckBox(ctx).apply {
            text = a.getString(R.string.i18n_software_rendering_low_ram_mode); isChecked = cfg.softwareRendering
        }
        col.addView(softwareRendering)

        // Icon compression
        col.addView(TextView(ctx).apply {
            text = a.getString(R.string.i18n_icon_compression); textSize = 16f
            setPadding(0, a.dpi(16f), 0, a.dpi(4f))
        })
        val compressions = listOf(1 to a.getString(R.string.i18n_off_1x), 2 to "2x", 4 to "4x")
        val compressionGroup = RadioGroup(ctx).apply { orientation = RadioGroup.VERTICAL }
        for ((factor, name) in compressions) compressionGroup.addView(RadioButton(ctx).apply {
            id = View.generateViewId(); text = name; tag = factor
            isChecked = factor == cfg.iconCompression
            setPadding(0, 0, a.dpi(12f), 0)
        })
        col.addView(compressionGroup)

        // Color depth
        col.addView(TextView(ctx).apply {
            text = a.getString(R.string.i18n_icon_color_depth); textSize = 16f
            setPadding(0, a.dpi(16f), 0, a.dpi(4f))
        })
        val depths = listOf("32" to a.getString(R.string.i18n_32_bit_full), "16" to a.getString(R.string.i18n_16_bit_low_ram), "4" to a.getString(R.string.i18n_4_bit_aggressive))
        val depthGroup = RadioGroup(ctx).apply { orientation = RadioGroup.VERTICAL }
        for ((key, name) in depths) depthGroup.addView(RadioButton(ctx).apply {
            id = View.generateViewId(); text = name; tag = key
            isChecked = key == cfg.colorDepth
            setPadding(0, 0, a.dpi(12f), 0)
        })
        col.addView(depthGroup)

        // Icon shape
        col.addView(TextView(ctx).apply {
            text = a.getString(R.string.i18n_icon_shape); textSize = 16f
            setPadding(0, a.dpi(16f), 0, a.dpi(4f))
        })
        val shapes = listOf("system" to a.getString(R.string.i18n_original), "square" to a.getString(R.string.i18n_square), "rounded" to a.getString(R.string.i18n_rounded_square),
            "round" to a.getString(R.string.i18n_round), "squircle" to a.getString(R.string.i18n_squircle), "flower" to a.getString(R.string.i18n_flower),
            "teardrop" to a.getString(R.string.i18n_teardrop), "pebble" to a.getString(R.string.i18n_pebble), "vessel" to a.getString(R.string.i18n_vessel),
            "pentagon" to a.getString(R.string.i18n_pentagon), "hexagon" to a.getString(R.string.i18n_hexagon), "heptagon" to a.getString(R.string.i18n_heptagon),
            "octagon" to a.getString(R.string.i18n_octagon))
        val shapeGroup = RadioGroup(ctx).apply { orientation = RadioGroup.VERTICAL }
        for ((key, name) in shapes) shapeGroup.addView(RadioButton(ctx).apply {
            id = View.generateViewId(); text = name; tag = key
            isChecked = key == cfg.iconShape
            setPadding(0, 0, a.dpi(12f), 0)
        })
        col.addView(shapeGroup)

        // Color mode
        col.addView(TextView(ctx).apply {
            text = a.getString(R.string.i18n_color_mode); textSize = 16f
            setPadding(0, a.dpi(16f), 0, a.dpi(4f))
        })
        val modes = listOf("system" to a.getString(R.string.i18n_follow_system), "day" to a.getString(R.string.i18n_day), "night" to a.getString(R.string.i18n_night))
        val modeGroup = RadioGroup(ctx).apply { orientation = RadioGroup.VERTICAL }
        for ((key, name) in modes) modeGroup.addView(RadioButton(ctx).apply {
            id = View.generateViewId(); text = name; tag = key
            isChecked = key == cfg.colorMode
            setPadding(0, 0, a.dpi(12f), 0)
        })
        col.addView(modeGroup)

        // App search overlay (opened by the search widgets)
        fun choice(title: String, options: List<Pair<String, String>>, current: String): RadioGroup {
            col.addView(TextView(ctx).apply {
                text = title; textSize = 16f
                setPadding(0, a.dpi(16f), 0, a.dpi(4f))
            })
            val g = RadioGroup(ctx).apply { orientation = RadioGroup.VERTICAL }
            for ((key, name) in options) g.addView(RadioButton(ctx).apply {
                id = View.generateViewId(); text = name; tag = key
                isChecked = key == current
                setPadding(0, 0, a.dpi(12f), 0)
            })
            col.addView(g)
            return g
        }
        fun RadioGroup.picked(fallback: String) = (0 until childCount).map { getChildAt(it) as RadioButton }
            .firstOrNull { it.isChecked }?.tag as? String ?: fallback
        val searchBarGroup = choice(a.getString(R.string.i18n_search_bar_position), listOf("top" to a.getString(R.string.i18n_top), "bottom" to a.getString(R.string.i18n_bottom)), cfg.searchBar)
        val searchModeGroup = choice(a.getString(R.string.i18n_search_size), listOf("big" to a.getString(R.string.i18n_big), "compact" to a.getString(R.string.i18n_compact)), cfg.searchMode)
        val labelPositionGroup = choice(a.getString(R.string.i18n_icon_label_placement),
            listOf("below" to a.getString(R.string.i18n_below_icon), "overlay" to a.getString(R.string.i18n_on_icon)), cfg.labelPosition)
        val indicatorGroup = choice(a.getString(R.string.i18n_page_indicator),
            listOf("dots" to a.getString(R.string.i18n_dots), "numbers" to a.getString(R.string.i18n_numbers), "hidden" to a.getString(R.string.i18n_hidden)), cfg.indicatorStyle)
        val newAppGroup = choice(a.getString(R.string.i18n_new_apps), listOf("home" to a.getString(R.string.i18n_home_screen), "drawer" to a.getString(R.string.i18n_app_drawer)), cfg.newAppLocation)
        val newAppX = picker(a.getString(R.string.i18n_new_apps_page_column_0_default_page), 0, LauncherConfig.MAX_PAGES, cfg.newAppPageX)
        val newAppY = picker(a.getString(R.string.i18n_new_apps_page_row_0_default_page), 0, LauncherConfig.MAX_PAGES, cfg.newAppPageY)

        // Home button on the default page
        col.addView(TextView(ctx).apply {
            text = a.getString(R.string.i18n_home_button_on_default_page); textSize = 16f
            setPadding(0, a.dpi(16f), 0, a.dpi(4f))
        })
        val actions = HomeAction.entries
        val group = RadioGroup(ctx)
        actions.forEachIndexed { i, act ->
            group.addView(RadioButton(ctx).apply {
                id = View.generateViewId(); text = act.displayLabel(a); tag = act
                isChecked = act == HomeAction.of(cfg.homeAction)
            })
        }
        col.addView(group)
        val status = TextView(ctx).apply {
            textSize = 13f
            alpha = 0.75f
            text = a.getString(R.string.access_status,
                a.getString(if (HomeActions.accessibilityOn()) R.string.status_on else R.string.status_off),
                a.getString(if (HomeActions.adminOn(a)) R.string.status_on else R.string.status_off))
        }
        col.addView(status)
        col.addView(Button(ctx, null, android.R.attr.borderlessButtonStyle).apply {
            text = a.getString(R.string.hidden_apps_count, a.hiddenApps.size)
            setOnClickListener { hiddenApps(a) { text = a.getString(R.string.hidden_apps_count, a.hiddenApps.size) } }
        })
        val links = LinearLayout(ctx)
        links.addView(Button(ctx, null, android.R.attr.borderlessButtonStyle).apply {
            text = a.getString(R.string.i18n_accessibility); setOnClickListener { HomeActions.openAccessibilitySettings(a) }
        })
        links.addView(Button(ctx, null, android.R.attr.borderlessButtonStyle).apply {
            if (HomeActions.adminOn(a)) {
                text = a.getString(R.string.i18n_remove_device_admin)
                setOnClickListener { HomeActions.removeAdmin(a); text = a.getString(R.string.i18n_device_admin_removed); isEnabled = false }
            } else {
                text = a.getString(R.string.i18n_device_admin); setOnClickListener { HomeActions.requestAdmin(a) }
            }
        })
        col.addView(links)
        val backup = LinearLayout(ctx)
        backup.addView(Button(ctx, null, android.R.attr.borderlessButtonStyle).apply {
            text = a.getString(R.string.i18n_export_settings); setOnClickListener { a.exportSettings() }
        })
        backup.addView(Button(ctx, null, android.R.attr.borderlessButtonStyle).apply {
            text = a.getString(R.string.i18n_import_settings); setOnClickListener { a.importSettings() }
        })
        col.addView(backup)

        b.setTitle(a.getString(R.string.i18n_home_screen))
            .setView(ScrollView(ctx).apply { addView(col) })
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                cfg.columns = cols.value; cfg.rows = rows.value
                cfg.pagesX = px.value; cfg.pagesY = py.value
                cfg.holes.removeAll { it % 1000 >= cfg.pagesX || it / 1000 >= cfg.pagesY }
                cfg.iconScale = scale.value; cfg.showLabels = labels.isChecked
                cfg.hapticFeedback = haptics.isChecked
                cfg.labelShadow = labelShadow.isChecked
                cfg.labelShadowStrength = shadowStrength.value
                cfg.labelSize = labelSize.value
                cfg.labelPosition = labelPositionGroup.picked("below")
                cfg.edgePadding = edgePadding.value
                cfg.widgetCornerRadius = cornerRadius.value
                cfg.indicatorStyle = indicatorGroup.picked("dots")
                cfg.indicatorSize = indicatorSize.value
                cfg.newAppLocation = newAppGroup.picked("home")
                cfg.newAppPageX = newAppX.value; cfg.newAppPageY = newAppY.value
                cfg.dockEnabled = dockEnabled.isChecked
                cfg.dockColumns = dockColumns.value
                cfg.dockPages = dockPages.value
                cfg.dockHeight = dockHeight.value
                cfg.snapNewWidgets = snapWidgets.isChecked
                cfg.diagonalSwipe = diagonal.isChecked
                cfg.freeScroll = freeScroll.isChecked
                cfg.iconShape = (0 until shapeGroup.childCount).map { shapeGroup.getChildAt(it) as RadioButton }
                    .firstOrNull { it.isChecked }?.tag as? String ?: "system"
                cfg.folderColumns = fcols.value; cfg.folderRows = frows.value
                val picked = (0 until group.childCount).map { group.getChildAt(it) as RadioButton }
                    .firstOrNull { it.isChecked }?.tag as? HomeAction
                cfg.homeAction = (picked ?: HomeAction.NONE).key
                cfg.searchBar = searchBarGroup.picked("top")
                cfg.searchMode = searchModeGroup.picked("big")
                cfg.colorMode = (0 until modeGroup.childCount).map { modeGroup.getChildAt(it) as RadioButton }
                    .firstOrNull { it.isChecked }?.tag as? String ?: "system"
                val wasAggressive = cfg.aggressiveMemory
                val wasCompression = cfg.iconCompression
                val wasLazy = cfg.lazyIcons
                val wasColorDepth = cfg.colorDepth
                val wasSoftware = cfg.softwareRendering
                cfg.aggressiveMemory = aggressiveMemory.isChecked
                cfg.lazyIcons = lazyIcons.isChecked
                cfg.softwareRendering = softwareRendering.isChecked
                cfg.iconCompression = (0 until compressionGroup.childCount)
                    .map { compressionGroup.getChildAt(it) as RadioButton }
                    .firstOrNull { it.isChecked }?.tag as? Int ?: 1
                cfg.colorDepth = (0 until depthGroup.childCount)
                    .map { depthGroup.getChildAt(it) as RadioButton }
                    .firstOrNull { it.isChecked }?.tag as? String ?: "32"
                if (wasSoftware != cfg.softwareRendering) {
                    a.toast(a.getString(R.string.extra_restarting_to_apply_rendering_mode))
                    a.save()
                    a.finishAffinity()
                    android.os.Process.killProcess(android.os.Process.myPid())
                } else if (wasAggressive != cfg.aggressiveMemory || wasCompression != cfg.iconCompression ||
                    wasLazy != cfg.lazyIcons || wasColorDepth != cfg.colorDepth) {
                    a.trimMemoryAggressively()
                    a.reloadApps()
                }
                onApply()
            }
            .show()
    }

    // ------------------------------------------------------------ first start

    /**
     * First start: offers to put apps into folders by package name. Suggested prefixes
     * (shared by several installed apps) are checkboxes; custom patterns go one folder per
     * line, several patterns on a line share a folder. [onDone] gets the chosen groups
     * (empty when skipped).
     */
    fun groupByPackage(a: LauncherActivity, components: List<String>, onDone: (List<List<String>>) -> Unit) {
        val b = builder(a)
        val ctx = b.context
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(a.dpi(24f), a.dpi(8f), a.dpi(24f), a.dpi(8f))
        }
        col.addView(TextView(ctx).apply {
            text = "Put apps whose package names match into folders. You can rename, " +
                "ungroup or rearrange them later."
            textSize = 14f
        })
        val suggestions = PackageGroups.suggest(components)
        val boxes = suggestions.map { (pattern, count) ->
            CheckBox(ctx).apply { text = "$pattern  ($count apps)"; tag = pattern }.also { col.addView(it) }
        }
        col.addView(TextView(ctx).apply {
            text = "Custom patterns: one folder per line, e.g. x.vladgba.*  (commas join " +
                "several patterns into one folder)"
            textSize = 13f
            setPadding(0, a.dpi(12f), 0, 0)
        })
        val custom = EditText(ctx).apply {
            hint = "x.vladgba.*\ncom.android.*, com.google.android.*"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            minLines = 2
        }
        col.addView(custom, LinearLayout.LayoutParams(-1, -2))
        b.setTitle(a.getString(R.string.extra_group_apps_by_package)).setView(ScrollView(ctx).apply { addView(col) })
            .setCancelable(false)
            .setNegativeButton("Skip") { _, _ -> onDone(emptyList()) }
            .setPositiveButton("Group") { _, _ ->
                val groups = custom.text.lines().map(PackageGroups::parseLine).filter { it.isNotEmpty() } +
                    boxes.filter { it.isChecked }.map { listOf(it.tag as String) }
                onDone(groups)
            }
            .show()
    }

    // ------------------------------------------------------------ widgets

    fun exactSize(a: LauncherActivity, w: Float, h: Float, onSet: (Float, Float) -> Unit) {
        val b = builder(a)
        val ctx = b.context
        fun field(hint: String, v: Float) = EditText(ctx).apply {
            this.hint = hint
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(v.roundToInt().toString())
            setSelectAllOnFocus(true)
        }
        val ew = field(a.getString(R.string.i18n_width_dp), w)
        val eh = field(a.getString(R.string.i18n_height_dp), h)
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(a.dpi(24f), a.dpi(8f), a.dpi(24f), 0)
            addView(TextView(ctx).apply { text = a.getString(R.string.i18n_width_dp) }); addView(ew)
            addView(TextView(ctx).apply { text = a.getString(R.string.i18n_height_dp) }); addView(eh)
        }
        b.setTitle(a.getString(R.string.i18n_widget_size)).setView(col)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val nw = ew.text.toString().toFloatOrNull() ?: w
                val nh = eh.text.toString().toFloatOrNull() ?: h
                onSet(nw, nh)
            }
            .show()
    }

    // ------------------------------------------------------------ folders

    fun rename(a: LauncherActivity, current: String, title: String = "Rename folder", onSet: (String) -> Unit) {
        val b = builder(a)
        val e = EditText(b.context).apply { setText(current); setSelectAllOnFocus(true); setSingleLine() }
        val wrap = LinearLayout(b.context).apply {
            setPadding(a.dpi(24f), a.dpi(8f), a.dpi(24f), 0)
            addView(e, LinearLayout.LayoutParams(-1, -2))
        }
        b.setTitle(title).setView(wrap)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                onSet(e.text.toString().trim().ifEmpty { current })
            }
            .show()
        e.requestFocus()
    }

    /** Pick an existing folder, or null for a.getString(R.string.extra_new_folder). */
    fun chooseFolder(a: LauncherActivity, folders: List<FolderItem>, onPick: (FolderItem?) -> Unit) {
        val names = listOf("➕  New folder") + folders.map { "${it.title}  (page ${it.pageX + 1},${it.pageY + 1})" }
        builder(a).setTitle(a.getString(R.string.i18n_move_to_folder))
            .setItems(names.toTypedArray()) { _, i -> onPick(if (i == 0) null else folders[i - 1]) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // ------------------------------------------------------------ custom icon & name

    /** Change an app's name and icon. Empty name = the app's own name. */
    fun editApp(a: LauncherActivity, component: String) = editItem(
        a, key = component,
        nameNow = a.customLabelOf(component) ?: "",
        hint = a.originalLabel(component),
        note = a.getString(R.string.extra_leave_the_name_empty_to_use_the_app_s_own_name),
        resetLabel = a.getString(R.string.extra_reset_icon),
        onName = { a.setCustomLabel(component, it) },
        preview = { v -> v.icon = a.iconFor(component) },
    )

    /** Same editor for folders; "reset" brings back the folder-style (app previews) icon. */
    fun editFolder(a: LauncherActivity, folder: FolderItem) = editItem(
        a, key = a.folderIconKey(folder),
        nameNow = folder.title,
        hint = a.getString(R.string.i18n_folder),
        note = "",
        resetLabel = a.getString(R.string.extra_folder_style_icon_default),
        onName = { a.renameFolder(folder, it) },
        preview = { v -> a.bindFolderIcon(folder, v) },
    )

    /**
     * Shared icon & name editor. [key] identifies the icon override
     * (app component or folder key). Icon: picture (with crop), another app's icon, or reset.
     */
    private fun editItem(
        a: LauncherActivity, key: String, nameNow: String, hint: String, note: String,
        resetLabel: String, onName: (String) -> Unit, preview: (AppIconView) -> Unit,
    ) {
        val b = builder(a)
        val ctx = b.context
        val icon = AppIconView(ctx).apply { showLabel = false; isClickable = false; shape = a.config.iconShape; preview(this) }
        val name = EditText(ctx).apply {
            setSingleLine()
            this.hint = hint
            setText(nameNow)
            setSelectAllOnFocus(true)
        }
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(a.dpi(24f), a.dpi(12f), a.dpi(24f), 0)
        }
        val top = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(icon, LinearLayout.LayoutParams(a.dpi(64f), a.dpi(64f)))
        top.addView(name, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = a.dpi(12f) })
        col.addView(top)
        if (note.isNotEmpty()) col.addView(TextView(ctx).apply {
            text = note; textSize = 12f; alpha = 0.7f
            setPadding(0, a.dpi(4f), 0, a.dpi(8f))
        })

        val dialog = b.setTitle(a.getString(R.string.i18n_edit_icon_name))
            .setView(ScrollView(ctx).apply { addView(col) })
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton("Save") { _, _ -> onName(name.text.toString().trim()) }
            .create()

        /** Icon actions keep whatever name was typed so far. */
        fun iconAction(label: String, enabled: Boolean = true, act: () -> Unit) {
            col.addView(Button(ctx, null, android.R.attr.borderlessButtonStyle).apply {
                text = label
                isEnabled = enabled
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setOnClickListener {
                    onName(name.text.toString().trim())
                    dialog.dismiss()
                    act()
                }
            })
        }
        iconAction(a.getString(R.string.i18n_choose_image)) { a.pickIconImage(key) }
        iconAction(a.getString(R.string.i18n_use_another_app_s_icon)) {
            pickApp(a, "Use icon of", onCancel = { a.reopenEditor(key) }) { c ->
                a.setCustomIcon(key, if (c == key) null else "app:$c")
                a.reopenEditor(key)
            }
        }
        iconAction(resetLabel, enabled = a.hasCustomIcon(key)) {
            a.setCustomIcon(key, null)
            a.reopenEditor(key)
        }
        dialog.show()
    }

    // ------------------------------------------------------------ hidden apps

    /** Checklist of all installed apps; checked = hidden from the home screen. */
    fun hiddenApps(a: LauncherActivity, onDone: () -> Unit = {}) {
        val list = a.apps.values.sortedBy { it.label.lowercase() }
        if (list.isEmpty()) { a.toast(a.getString(R.string.i18n_apps_are_still_loading)); return }
        val checked = BooleanArray(list.size) { list[it].component in a.hiddenApps }
        builder(a).setTitle(a.getString(R.string.i18n_hidden_apps))
            .setMultiChoiceItems(list.map { it.label }.toTypedArray(), checked) { _, i, on -> checked[i] = on }
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                a.setHidden(list.indices.filter { checked[it] }.map { list[it].component }.toSet() +
                        // keep hidden entries for apps not currently installed
                        a.hiddenApps.filter { c -> list.none { it.component == c } })
                onDone()
            }
            .show()
    }

    // ------------------------------------------------------------ icon gestures

    /** Per-app swipe actions: one row per direction; tap a row to change it. */
    fun gestures(a: LauncherActivity, component: String) {
        val rows = GESTURE_DIRS.map { d -> "${gestureDirLabel(d)}:  ${a.describeGesture(a.gestureFor(component, d))}" }
        builder(a).setTitle(a.getString(R.string.swipe_gestures_for, a.labelFor(component)))
            .setItems(rows.toTypedArray()) { _, i -> chooseGesture(a, component, GESTURE_DIRS[i]) }
            .setPositiveButton(a.getString(R.string.i18n_done), null)
            .show()
    }

    private fun chooseGesture(a: LauncherActivity, component: String, dir: String) {
        val pkg = component.substringBefore('/')
        val ownShortcuts = a.shortcuts.forPackage(pkg)
        val options = mutableListOf<Pair<String, () -> Unit>>()
        val back = { gestures(a, component) }
        fun set(spec: String?) { a.setGesture(component, dir, spec); back() }

        options += a.getString(R.string.i18n_nothing) to { set(null) }
        if (ownShortcuts.isNotEmpty()) options += "${a.labelFor(component)} shortcut…" to {
            pickShortcut(a, pkg, onCancel = back) { id -> set("shortcut:$pkg|$id") }
        }
        options += "Open app…" to { pickApp(a, "Open app", onCancel = back) { c -> set("app:$c") } }
        if (a.shortcuts.available) options += "Other app's shortcut…" to {
            pickApp(a, "Shortcut from", onCancel = back) { c ->
                val p = c.substringBefore('/')
                pickShortcut(a, p, onCancel = back) { id -> set("shortcut:$p|$id") }
            }
        }
        for (act in HomeAction.entries) if (act != HomeAction.NONE) options += act.displayLabel(a) to { set("sys:${act.key}") }

        builder(a).setTitle(gestureDirLabel(dir))
            .setItems(options.map { it.first }.toTypedArray()) { _, i -> options[i].second() }
            .setNegativeButton(android.R.string.cancel) { _, _ -> back() }
            .show()
    }

    /** Icon + text rows for list dialogs. */
    private fun iconAdapter(ctx: Context, items: List<Pair<Drawable?, String>>) = object : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(p: Int) = items[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, convert: View?, parent: ViewGroup): View {
            val row = (convert as? LinearLayout) ?: LinearLayout(ctx).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(ctx.dpi(20f), ctx.dpi(8f), ctx.dpi(20f), ctx.dpi(8f))
                addView(ImageView(ctx), LinearLayout.LayoutParams(ctx.dpi(36f), ctx.dpi(36f)))
                addView(TextView(ctx).apply { setPadding(ctx.dpi(16f), 0, 0, 0); textSize = 15f },
                    LinearLayout.LayoutParams(0, -2, 1f))
            }
            (row.getChildAt(0) as ImageView).setImageDrawable(items[p].first)
            (row.getChildAt(1) as TextView).text = items[p].second
            return row
        }
    }

    fun pickApp(a: LauncherActivity, title: String, onCancel: () -> Unit = {}, onPick: (String) -> Unit) {
        val list = a.apps.values.sortedBy { it.label.lowercase() }
        val b = builder(a)
        b.setTitle(title)
            .setAdapter(iconAdapter(b.context, list.map { (a.iconFor(it.component) ?: it.icon) to it.label })) { _, i -> onPick(list[i].component) }
            .setNegativeButton(android.R.string.cancel) { _, _ -> onCancel() }
            .show()
    }

    fun pickShortcut(a: LauncherActivity, pkg: String, onCancel: () -> Unit = {}, onPick: (String) -> Unit) {
        if (!a.shortcuts.available) { a.toast("pLauncher must be the default home app to read shortcuts"); onCancel(); return }
        val list = a.shortcuts.forPackage(pkg)
        if (list.isEmpty()) { a.toast(a.getString(R.string.extra_this_app_has_no_shortcuts)); onCancel(); return }
        val b = builder(a)
        b.setTitle(a.getString(R.string.i18n_shortcut))
            .setAdapter(iconAdapter(b.context, list.map { a.shortcuts.icon(it) to a.shortcuts.label(it) })) { _, i ->
                onPick(list[i].id)
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> onCancel() }
            .show()
    }
}
