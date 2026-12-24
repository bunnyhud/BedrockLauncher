package dev.block.launcher

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.media.MediaPlayer
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.*
import android.text.Editable
import android.text.TextWatcher
import android.content.res.ColorStateList
import com.google.android.material.button.MaterialButton
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONObject

class MainActivity : Activity() {
    private val game = "com.mojang.minecraftpe"
    private lateinit var body: LinearLayout
    private var tab = "ОБЗОР"
    private var activeEdition = "BEDROCK"
    private var busy = false
    private var musicPlayer: MediaPlayer? = null
    private var musicPrepared = false
    private var musicUri: Uri? = null
    private var musicTitle = "Песня не выбрана"
    private var musicStatusView: TextView? = null
    private val bg = Color.rgb(13, 27, 43)
    private val surface = Color.argb(218, 16, 29, 46)
    private val surface2 = Color.argb(230, 25, 43, 64)
    private val green = Color.rgb(77, 166, 255)
    private val pale = Color.rgb(255, 255, 255)
    private val muted = Color.rgb(165, 184, 205)
    private val border = Color.rgb(42, 55, 71)

    private fun dp(v: Int) = ((v * resources.displayMetrics.density) * 0.94f).toInt().coerceAtLeast(if (v > 0) 1 else 0)
    private fun shape(color: Int, stroke: Int = border, radius: Int = 10) =
        GradientDrawable().apply { setColor(color); setStroke(dp(1), stroke); cornerRadius = dp(radius).toFloat() }
    private fun vertical() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun horizontal() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private fun text(value: String, size: Float = 14f, color: Int = pale, bold: Boolean = false) =
        TextView(this).apply {
            text = value; textSize = size * 0.95f; setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
    private fun action(value: String, primary: Boolean = false, onClick: () -> Unit) =
        MaterialButton(this).apply {
            text = value; isAllCaps = false; textSize = 12.5f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            backgroundTintList = ColorStateList.valueOf(if (primary) green else surface2)
            strokeColor = ColorStateList.valueOf(if (primary) green else border)
            strokeWidth = dp(1)
            cornerRadius = dp(9)
            rippleColor = ColorStateList.valueOf(Color.argb(55, 255, 255, 255))
            insetTop = 0; insetBottom = 0
            setPadding(dp(12), 0, dp(12), 0)
            setOnClickListener { onClick() }
        }

    @Suppress("DEPRECATION")
    private fun hideSystemUi() {
        window.decorView.systemUiVisibility = (
            android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
                android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        )
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        hideSystemUi()
        tab = state?.getString("tab") ?: "ОБЗОР"
        activeEdition = state?.getString("edition")
            ?: getSharedPreferences("nexora_launcher", MODE_PRIVATE).getString("edition", "BEDROCK")
            ?: "BEDROCK"
        if (tab == "JAVA") activeEdition = "JAVA"
        val musicPrefs = getSharedPreferences("nexora_music", MODE_PRIVATE)
        musicUri = musicPrefs.getString("uri", null)?.let { Uri.parse(it) }
        musicTitle = musicPrefs.getString("title", "Песня не выбрана") ?: "Песня не выбрана"
        render()
    }
    override fun onSaveInstanceState(out: Bundle) {
        out.putString("tab", tab)
        out.putString("edition", activeEdition)
        super.onSaveInstanceState(out)
    }

    private fun selectEdition(edition: String) {
        activeEdition = edition
        getSharedPreferences("nexora_launcher", MODE_PRIVATE).edit().putString("edition", edition).apply()
        tab = if (edition == "JAVA") "JAVA" else "ОБЗОР"
        render()
    }

    private fun javaRuntimeStatus(): String {
        val count = JavaRuntimeManager.list(this).size
        return if (count == 0) "JRE НЕ УСТАНОВЛЕНА" else "$count RUNTIME"
    }

    private fun render() {
        val root = vertical().apply {
            setBackgroundColor(bg)
            setPadding(dp(9), dp(7), dp(9), dp(7))
            fitsSystemWindows = true
        }
        val shell = horizontal().apply { gravity = Gravity.TOP }
        val sidebar = vertical().apply {
            background = shape(Color.rgb(10, 20, 34), Color.rgb(30, 48, 68), 15)
            setPadding(dp(5), dp(8), dp(5), dp(8))
        }
        sidebar.addView(text("⬡", 25f, green, true).apply {
            gravity = Gravity.CENTER
            setShadowLayer(dp(9).toFloat(), 0f, 0f, Color.argb(150, 77, 166, 255))
            setPadding(0, dp(1), 0, dp(1))
        }, LinearLayout.LayoutParams(-1, dp(31)))
        sidebar.addView(text("NEXORA", 9f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.08f
        }, LinearLayout.LayoutParams(-1, dp(22)).apply { bottomMargin = dp(7) })

        val navItems = listOf(
            "ОБЗОР" to "⌂",
            "КАТАЛОГ" to "✣",
            "СКИНЫ" to "♙",
            "СЕРВЕРЫ" to "▤",
            "НАСТРОЙКИ" to "⚙",
            "ДОПОЛНЕНИЯ" to "◇",
            "РЕСУРСЫ" to "▧",
            "МИРЫ" to "◈",
            "ИЗБРАННОЕ" to "★",
            "JAVA" to "☕",
            "ВЕРСИИ" to "◷",
            "СБОРКИ" to "▣",
            "ПРОФИЛИ" to "▤",
            "МУЗЫКА" to "♫"
        )
        val navList = vertical()
        navItems.forEach { (item, symbol) ->
            val selected = tab == item || (item == "КАТАЛОГ" && tab == "КАТАЛОГ")
            navList.addView(vertical().apply {
                gravity = Gravity.CENTER
                background = shape(
                    if (selected) Color.argb(48, 77, 166, 255) else Color.TRANSPARENT,
                    if (selected) green else Color.TRANSPARENT, 10
                )
                addView(text(symbol, 23f, if (selected) green else Color.rgb(166, 181, 205), true).apply {
                    gravity = Gravity.CENTER
                    setShadowLayer(if (selected) dp(5).toFloat() else 0f, 0f, 0f, Color.argb(130, 77, 166, 255))
                })
                addView(text(
                    when(item) {
                        "ОБЗОР" -> "Главная"
                        "КАТАЛОГ" -> "Моды"
                        "МУЗЫКА" -> "Музыка"
                        "СКИНЫ" -> "Скины"
                        "СЕРВЕРЫ" -> "Серверы"
                        "НАСТРОЙКИ" -> "Настройки"
                        else -> item.lowercase().replaceFirstChar { it.uppercase() }
                    }, 8f, if (selected) Color.WHITE else muted, selected
                ).apply { gravity = Gravity.CENTER; maxLines = 1 })
                setPadding(dp(2), dp(4), dp(2), dp(4))
                setOnClickListener {
                    if (item == "JAVA") {
                        activeEdition = "JAVA"
                        getSharedPreferences("nexora_launcher", MODE_PRIVATE).edit().putString("edition", activeEdition).apply()
                    }
                    if (tab != item) { tab = item; render() }
                }
            }, LinearLayout.LayoutParams(-1, dp(49)).apply { bottomMargin = dp(3) })
        }
        sidebar.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = android.view.View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(navList)
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        shell.addView(sidebar, LinearLayout.LayoutParams(dp(76), -1).apply { rightMargin = dp(9) })

        val workspace = vertical()
        val top = horizontal().apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(8), dp(5))
        }
        top.addView(action("☕  JAVA", activeEdition == "JAVA") { selectEdition("JAVA") },
            LinearLayout.LayoutParams(dp(112), dp(32)).apply { rightMargin = dp(5) })
        top.addView(action("▣  BEDROCK", activeEdition == "BEDROCK") { selectEdition("BEDROCK") },
            LinearLayout.LayoutParams(dp(126), dp(32)).apply { rightMargin = dp(8) })
        top.addView(android.view.View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val gameStatus = text(
            if (activeEdition == "JAVA") "●  JAVA ENGINE • ${javaRuntimeStatus()}"
            else if (version() == null) "●  BEDROCK НЕ НАЙДЕНА" else "●  BEDROCK ${version()}",
            9f, if (activeEdition == "JAVA" || version() != null) green else Color.rgb(255, 190, 100), true
        )
        top.addView(gameStatus)
        top.addView(android.view.View(this), LinearLayout.LayoutParams(dp(12), 1))
        top.addView(text("🧑🏻", 22f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = shape(Color.rgb(18, 38, 58), green, 22)
            setPadding(dp(5), dp(1), dp(5), dp(1))
        })
        top.addView(text("@игрок_2024", 11f, Color.WHITE, true).apply {
            setPadding(dp(6), 0, 0, 0)
        })
        workspace.addView(top, LinearLayout.LayoutParams(-1, dp(37)))

        body = vertical()
        workspace.addView(ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(body)
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        shell.addView(workspace, LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(shell, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        hideSystemUi()
        when (tab) {
            "ОБЗОР" -> overview()
            "СБОРКИ" -> library("СБОРКИ", listOf("mcpack", "mcaddon", "mcworld", "zip"))
            "ПРОФИЛИ" -> profilesPage()
            "ДОПОЛНЕНИЯ" -> library("ДОПОЛНЕНИЯ", listOf("mcaddon", "mcpack"))
            "РЕСУРСЫ" -> library("РЕСУРС-ПАКИ", listOf("mcpack"))
            "МИРЫ" -> library("МИРЫ", listOf("mcworld"))
            "СКИНЫ" -> library("СКИНЫ", listOf("png"))
            "КАТАЛОГ" -> catalog()
            "ИЗБРАННОЕ" -> favorites()
            "ВЕРСИИ" -> versions()
            "JAVA" -> javaCatalog()
            "JAVA_SETTINGS" -> javaSettingsPage()
            "СЕРВЕРЫ" -> servers()
            "НАСТРОЙКИ" -> settings()
            "МУЗЫКА" -> musicPage()
        }
    }

    private fun addHeading(title: String, subtitle: String) {
        body.addView(text(title, 21f, pale, true))
        body.addView(text(subtitle, 12f, muted))
    }
    private fun card(content: LinearLayout) {
        content.background = getDrawable(R.drawable.nexora_glass)
        content.elevation = dp(4).toFloat()
        content.setPadding(dp(13), dp(10), dp(13), dp(10))
        body.addView(content, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
    }
    private fun overview() {
        val hero = FrameLayout(this).apply {
            background = getDrawable(R.drawable.nexora_hero)
            clipToOutline = true
            elevation = dp(5).toFloat()
        }
        val shade = android.view.View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(65, 5, 13, 25), Color.argb(125, 5, 13, 25), Color.argb(205, 5, 13, 25))
            )
        }
        hero.addView(shade, FrameLayout.LayoutParams(-1, -1))

        val profile = horizontal().apply {
            gravity = Gravity.CENTER_VERTICAL
            background = shape(Color.argb(175, 9, 22, 38), Color.argb(120, 77, 166, 255), 24)
            setPadding(dp(8), dp(4), dp(12), dp(4))
        }
        profile.addView(text("🧑🏻", 21f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = shape(Color.rgb(21, 48, 71), green, 22)
            setPadding(dp(4), dp(1), dp(4), dp(1))
        })
        profile.addView(text("@игрок_2024", 11f, Color.WHITE, true).apply { setPadding(dp(6), 0, 0, 0) })
        hero.addView(profile, FrameLayout.LayoutParams(-2, dp(42), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(13); rightMargin = dp(14)
        })

        lateinit var versionButton: MaterialButton
        versionButton = action("Версия ${version() ?: "не найдена"}   ▾") {
            val popup = android.widget.PopupMenu(this, versionButton)
            popup.menu.add("Текущая версия: ${version() ?: "не установлена"}")
            popup.menu.add("Открыть страницу Minecraft")
            popup.setOnMenuItemClickListener { item ->
                if (item.title.toString().startsWith("Открыть")) openMinecraftStore()
                else toast("Версия определяется установленной игрой Minecraft.")
                true
            }
            popup.show()
        }
        versionButton.backgroundTintList = ColorStateList.valueOf(Color.argb(205, 12, 31, 47))
        versionButton.strokeColor = ColorStateList.valueOf(Color.rgb(88, 174, 190))
        hero.addView(versionButton, FrameLayout.LayoutParams(dp(190), dp(42), Gravity.BOTTOM or Gravity.START).apply {
            leftMargin = dp(17); bottomMargin = dp(18)
        })

        val center = vertical().apply { gravity = Gravity.CENTER }
        center.addView(text("Играть", 39f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setShadowLayer(dp(10).toFloat(), 0f, 0f, Color.argb(170, 77, 166, 255))
        }, LinearLayout.LayoutParams(-1, dp(60)))
        center.addView(text("MINECRAFT BEDROCK  •  NEXORA LAUNCHER", 9f, Color.rgb(205, 221, 239), true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.12f
        })
        hero.addView(center, FrameLayout.LayoutParams(dp(330), dp(104), Gravity.CENTER))

        val buttons = horizontal().apply {
            gravity = Gravity.CENTER
        }
        buttons.addView(action("▶  ИГРАТЬ", true) { launchGame() },
            LinearLayout.LayoutParams(dp(132), dp(40)).apply { rightMargin = dp(12) })
        buttons.addView(action("⚙  НАСТРОЙКИ") { tab = "НАСТРОЙКИ"; render() },
            LinearLayout.LayoutParams(dp(142), dp(40)))
        hero.addView(buttons, FrameLayout.LayoutParams(-2, dp(48), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(14)
        })

        body.addView(hero, LinearLayout.LayoutParams(-1, dp(330)).apply { bottomMargin = dp(9) })

        val quick = horizontal().apply {
            background = shape(Color.rgb(16, 31, 48), border, 12)
            setPadding(dp(9), dp(6), dp(9), dp(6))
        }
        val stats = vertical()
        stats.addView(text("ТВОЯ БИБЛИОТЕКА", 12f, Color.WHITE, true))
        stats.addView(text("${importedFiles().size} файлов  •  ${version() ?: "Minecraft не найдена"}", 9f, muted))
        quick.addView(stats, LinearLayout.LayoutParams(0, -2, 1f))
        quick.addView(action("МОИ МОДЫ") { tab = "ДОПОЛНЕНИЯ"; render() },
            LinearLayout.LayoutParams(-2, dp(38)).apply { rightMargin = dp(5) })
        quick.addView(action("КАТАЛОГ", true) { tab = "КАТАЛОГ"; render() },
            LinearLayout.LayoutParams(-2, dp(38)))
        body.addView(quick)
    }

    private fun musicPage() {
        addHeading("NEXORA MUSIC", "Твой саундтрек для мира Bedrock • автоматический повтор")
        val panel = vertical().apply {
            background = shape(Color.rgb(13, 31, 48), green, 15)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        panel.addView(text("♫  ТВОЙ ПЛЕЙЛИСТ", 12f, green, true))
        panel.addView(text(musicTitle, 20f, Color.WHITE, true).apply {
            maxLines = 2
            setPadding(0, dp(9), 0, dp(4))
        })
        musicStatusView = text(if (musicPrepared && musicPlayer?.isPlaying == true) "●  Сейчас играет" else if (musicUri == null) "Выбери аудиофайл с телефона" else "Трек готов к запуску", 11f, muted)
        panel.addView(musicStatusView)
        val controls = horizontal().apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(7)) }
        controls.addView(action("▶  ИГРАТЬ", true) { startMusic() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(6) })
        controls.addView(action("Ⅱ  ПАУЗА") { pauseMusic() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(6) })
        panel.addView(controls)
        panel.addView(action("♫  ВЫБРАТЬ ПЕСНЮ", true) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "audio/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }, 101)
        }, LinearLayout.LayoutParams(-1, dp(44)))
        val repeat = CheckBox(this).apply {
            text = "Повторять бесконечно"
            setTextColor(Color.WHITE)
            buttonTintList = ColorStateList.valueOf(green)
            isChecked = true
            isEnabled = false
        }
        panel.addView(repeat)
        panel.addView(text("ГРОМКОСТЬ", 10f, muted, true))
        val volume = SeekBar(this).apply {
            max = 100
            progress = 75
            progressTintList = ColorStateList.valueOf(green)
            thumbTintList = ColorStateList.valueOf(green)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val level = progress.coerceIn(0, 100) / 100f
                    musicPlayer?.setVolume(level, level)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        panel.addView(volume, LinearLayout.LayoutParams(-1, dp(38)))
        body.addView(panel, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        val note = vertical()
        note.addView(text("КАК ЭТО РАБОТАЕТ", 13f, green, true))
        note.addView(text("Выбери MP3, M4A или другой поддерживаемый Android аудиофайл. NEXORA запомнит его и будет повторять без остановки, пока работает плеер.", 11f, pale))
        note.addView(text("Музыка не вшивается в APK — используется твой файл с телефона.", 10f, muted))
        card(note)
    }

    private fun startMusic() {
        val uri = musicUri
        if (uri == null) {
            toast("Сначала выбери песню с телефона")
            return
        }
        try {
            if (musicPlayer != null && musicPrepared) {
                musicPlayer?.start()
                musicStatusView?.text = "●  Сейчас играет • повтор включён"
                return
            }
            musicPlayer?.release()
            musicPrepared = false
            musicStatusView?.text = "Загружаем аудио…"
            val player = MediaPlayer()
            musicPlayer = player
            player.isLooping = true
            player.setVolume(0.75f, 0.75f)
            player.setOnPreparedListener {
                musicPrepared = true
                it.start()
                musicStatusView?.text = "●  Сейчас играет • повтор включён"
            }
            player.setOnErrorListener { _, _, _ ->
                musicPrepared = false
                musicStatusView?.text = "Не удалось воспроизвести этот формат"
                toast("Не удалось открыть аудиофайл")
                true
            }
            player.setDataSource(this, uri)
            player.prepareAsync()
        } catch (e: Exception) {
            musicStatusView?.text = "Ошибка воспроизведения"
            toast("Не удалось запустить песню: ${e.message ?: "ошибка"}")
        }
    }

    private fun pauseMusic() {
        try {
            if (musicPlayer?.isPlaying == true) musicPlayer?.pause()
            musicStatusView?.text = "Ⅱ  Пауза"
        } catch (_: Exception) {
            toast("Плеер ещё не готов")
        }
    }

    private fun openMinecraftStore() {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$game"))) }
        catch (_: Exception) {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$game"))) }
            catch (_: Exception) { toast("Магазин приложений недоступен") }
        }
    }

    private fun servers() {
        addHeading("СЕРВЕРЫ", "Список серверов Minecraft Bedrock")
        val box = vertical()
        box.addView(text("ИГРАТЬ С ДРУЗЬЯМИ", 17f, Color.WHITE, true))
        box.addView(text("IP-адреса и порты серверов можно добавлять непосредственно в Minecraft. Здесь появится твоя коллекция серверов.", 12f, pale))
        box.addView(action("ОТКРЫТЬ MINECRAFT", true) { launchGame() })
        card(box)
    }

    private fun library(title: String, extensions: List<String>) {
        addHeading(title, "Локальные файлы и управление библиотекой.")
        body.addView(action("↓ СКАЧАТЬ ПО ССЫЛКЕ", true) { downloadDialog() }, LinearLayout.LayoutParams(-1, dp(44)))
        val files = importedFiles().filter { extensions.contains(it.extension.lowercase()) }
        val count = text("${files.size} ФАЙЛ(ОВ)", 11f, green, true).apply { setPadding(0, dp(12), 0, dp(6)) }
        body.addView(count)
        val search = EditText(this).apply {
            hint = "⌕  Поиск по названию..."
            setSingleLine(true); textSize = 13f
            setTextColor(pale); setHintTextColor(muted)
            background = getDrawable(R.drawable.nexora_glass)
            setPadding(dp(13), dp(3), dp(13), dp(3))
        }
        body.addView(search, LinearLayout.LayoutParams(-1, dp(44)).apply { bottomMargin = dp(9) })
        val results = vertical()
        body.addView(results)
        fun updateResults(query: String) {
            results.removeAllViews()
            val filtered = files.filter { it.name.contains(query.trim(), ignoreCase = true) }
            count.text = "${filtered.size} ФАЙЛ(ОВ)"
            showFiles(filtered, results)
        }
        updateResults("")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { updateResults(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun showFiles(files: List<File>, container: LinearLayout = body) {
        if (files.isEmpty()) {
            val empty = vertical().apply {
                gravity = Gravity.CENTER
                addView(text("Здесь пока пусто", 17f, pale, true).apply { gravity = Gravity.CENTER })
                addView(text("Найди нужный контент во вкладке «Каталог» и скачай его по ссылке.", 11f, muted).apply { gravity = Gravity.CENTER })
            }
            empty.background = getDrawable(R.drawable.nexora_glass)
            empty.setPadding(dp(12), dp(14), dp(12), dp(14))
            container.addView(empty, LinearLayout.LayoutParams(-1, -2))
            return
        }
        files.forEach { file ->
            val row = horizontal().apply { background = getDrawable(R.drawable.nexora_glass); setPadding(dp(10), dp(6), dp(5), dp(6)) }
            val info = vertical()
            info.addView(text(file.name, 13f, pale, true))
            info.addView(text("${file.extension.uppercase()}  •  ${formatSize(file.length())}", 10f, muted))
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(action(if (isFavorite(file)) "★" else "☆") { toggleFavorite(file); render() })
            row.addView(action(if (file.extension.equals("jar", true) || file.extension.equals("mrpack", true)) "JAVA" else "ОТКРЫТЬ") { if (file.extension.equals("jar", true) || file.extension.equals("mrpack", true)) toast("Файл сохранён для Java-сборки") else openInMinecraft(file) })
            row.addView(action("×") { confirmDelete(file) })
            container.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        }
    }

    private var bedrockQuery = ""
    private var bedrockCategory = 0
    private var bedrockPage = 1
    private var bedrockLoading = false
    private var bedrockList: LinearLayout? = null
    private var bedrockStatus: TextView? = null
    private val bedrockCats = listOf("ВСЁ", "АДДОНЫ", "КАРТЫ", "ТЕКСТУРЫ", "СКИНЫ")
    private val bedrockIds = listOf(0, 1, 2, 3, 6)

    private fun catalog() {
        addHeading("NEXORA DISCOVERY", "Каталог Minecraft Bedrock • обложки, авторы и загрузки")
        val hero = vertical().apply {
            background = shape(Color.argb(225, 22, 48, 29), green, 14)
            setPadding(dp(13), dp(10), dp(13), dp(10))
            addView(text("✦  БОЛЬШОЙ КАТАЛОГ BEDROCK", 17f, Color.WHITE, true))
            addView(text("Листай дополнения, карты, текстуры и скины. Нажми «Скачать» — файл попадёт в библиотеку NEXORA.", 11f, pale))
            addView(text("MCPEDL • реальные файлы • без ручного ввода ссылок", 9f, muted))
        }
        body.addView(hero, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        val search = EditText(this).apply {
            hint = "⌕  Поиск: мебель, оружие, карты..."
            setSingleLine(true); textSize = 13f; setTextColor(pale); setHintTextColor(muted)
            background = getDrawable(R.drawable.nexora_glass)
            setPadding(dp(12), dp(3), dp(12), dp(3)); setText(bedrockQuery)
        }
        body.addView(search, LinearLayout.LayoutParams(-1, dp(43)).apply { bottomMargin = dp(6) })
        val filters = horizontal()
        bedrockCats.forEachIndexed { index, label ->
            filters.addView(action(label, bedrockCategory == index) {
                bedrockCategory = index; bedrockPage = 1; loadBedrockCatalog()
            }, LinearLayout.LayoutParams(-2, dp(35)).apply { rightMargin = dp(5) })
        }
        body.addView(ScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(filters) }, LinearLayout.LayoutParams(-1, dp(42)))
        bedrockStatus = text("ЗАГРУЖАЕМ КАТАЛОГ…", 10f, green, true).apply { setPadding(0, dp(8), 0, dp(5)) }
        body.addView(bedrockStatus)
        bedrockList = vertical()
        body.addView(bedrockList)
        search.addTextChangedListener(object : TextWatcher {
            private var stamp = 0L
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                bedrockQuery = s?.toString().orEmpty()
                val now = System.currentTimeMillis(); stamp = now
                search.postDelayed({ if (stamp == now) { bedrockPage = 1; loadBedrockCatalog() } }, 450)
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        loadBedrockCatalog()
    }

    private fun loadBedrockCatalog() {
        val list = bedrockList ?: return
        if (bedrockLoading) return
        bedrockLoading = true
        bedrockStatus?.text = "ЗАГРУЖАЕМ КОНТЕНТ…"
        if (bedrockPage == 1) list.removeAllViews()
        Thread {
            try {
                val query = URLEncoder.encode(bedrockQuery, "UTF-8")
                val typeId = bedrockIds[bedrockCategory]
                val pages = if (bedrockQuery.isBlank() && bedrockPage == 1) 5 else 1
                val all = mutableListOf<JSONObject>()
                for (offset in 0 until pages) {
                    val type = if (typeId == 0) "" else "&type_id=" + typeId
                    val q = if (bedrockQuery.isBlank()) "" else "&q=" + query
                    val url = URL("https://api.mcpedl.com/api/search/advanced?page=" + (bedrockPage + offset) + q + type)
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 12000; readTimeout = 20000
                        setRequestProperty("Accept", "application/json")
                        setRequestProperty("User-Agent", "NEXORA-BEDROCK/0.8.0 Android")
                    }
                    val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val results = root.optJSONArray("results") ?: org.json.JSONArray()
                    for (i in 0 until results.length()) all.add(results.getJSONObject(i))
                    conn.disconnect()
                }
                val unique = all.distinctBy { it.optString("slug") }.sortedByDescending { it.optLong("downloadCount") }
                runOnUiThread {
                    if (tab != "КАТАЛОГ") { bedrockLoading = false; return@runOnUiThread }
                    bedrockStatus?.text = unique.size.toString() + " КАРТОЧЕК • MCPEDL"
                    if (unique.isEmpty()) list.addView(text("Ничего не найдено. Попробуй другое название.", 12f, muted))
                    unique.forEach { addBedrockCard(it, list) }
                    if (unique.size >= 15) list.addView(action("ПОКАЗАТЬ ЕЩЁ 100+", true) {
                        bedrockPage += if (bedrockQuery.isBlank() && bedrockPage == 1) 5 else 1
                        loadBedrockCatalog()
                    }, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(7) })
                    bedrockLoading = false
                }
            } catch (e: Exception) {
                runOnUiThread {
                    bedrockLoading = false
                    bedrockStatus?.text = "КАТАЛОГ НЕДОСТУПЕН"
                    list.addView(text("Ошибка загрузки: " + (e.message ?: "нет соединения") + ". Попробуй обновить.", 11f, muted))
                }
            }
        }.start()
    }

    private fun addBedrockCard(item: JSONObject, container: LinearLayout) {
        val title = item.optString("title", "Без названия")
        val slug = item.optString("slug")
        val summary = item.optString("summary", "Описание не указано")
        val author = item.optString("display_name").ifBlank { item.optString("user_nicename", "Автор") }
        val coverUrl = item.optString("image")
        val row = horizontal().apply { background = getDrawable(R.drawable.nexora_glass); setPadding(dp(8), dp(7), dp(8), dp(7)); gravity = Gravity.TOP }
        val cover = ImageView(this).apply { background = shape(surface2, green, 9); scaleType = ImageView.ScaleType.CENTER_CROP }
        row.addView(cover, LinearLayout.LayoutParams(dp(76), dp(76)).apply { rightMargin = dp(9) })
        if (coverUrl.startsWith("https://")) loadCatalogImage(coverUrl, cover)
        val info = vertical()
        info.addView(text(title, 14f, Color.WHITE, true))
        info.addView(text(summary, 10f, pale))
        info.addView(text("Автор: " + author + "  •  ⇩ " + formatDownloads(item.optLong("downloadCount")), 9f, green, true))
        val buttons = horizontal()
        buttons.addView(action("ПОДРОБНЕЕ") { showBedrockDetails(item) }, LinearLayout.LayoutParams(0, dp(34), 1f).apply { rightMargin = dp(5) })
        buttons.addView(action("↓ СКАЧАТЬ", true) { resolveBedrockFiles(slug, title) }, LinearLayout.LayoutParams(0, dp(34), 1f))
        info.addView(buttons)
        row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        container.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
    }

    private fun formatDownloads(value: Long): String = when {
        value >= 1000000 -> String.format("%.1fM загрузок", value / 1000000f)
        value >= 1000 -> String.format("%.1fK загрузок", value / 1000f)
        else -> value.toString() + " загрузок"
    }

    private fun loadCatalogImage(address: String, view: ImageView) {
        Thread {
            try {
                val conn = (URL(address).openConnection() as HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 10000 }
                val bitmap = android.graphics.BitmapFactory.decodeStream(conn.inputStream)
                conn.disconnect()
                if (bitmap != null) runOnUiThread { view.setImageBitmap(bitmap) }
            } catch (_: Exception) {}
        }.start()
    }

    private fun showBedrockDetails(item: JSONObject) {
        val title = item.optString("title", "Дополнение")
        val slug = item.optString("slug")
        val author = item.optString("display_name").ifBlank { item.optString("user_nicename", "Автор") }
        val panel = vertical().apply { setPadding(dp(8), dp(4), dp(8), 0) }
        panel.addView(text("Автор: " + author, 12f, green, true))
        panel.addView(text(item.optString("summary", "Описание отсутствует"), 13f, pale))
        panel.addView(text("Загрузок: " + formatDownloads(item.optLong("downloadCount")), 11f, muted))
        panel.addView(text("Источник: MCPEDL", 10f, muted))
        android.app.AlertDialog.Builder(this).setTitle(title).setView(panel)
            .setNegativeButton("ЗАКРЫТЬ", null)
            .setNeutralButton("СТРАНИЦА АВТОРА") { _, _ -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://mcpedl.com/" + slug + "/"))) }
            .setPositiveButton("НАЙТИ ФАЙЛЫ") { _, _ -> resolveBedrockFiles(slug, title) }.show()
    }

    private fun resolveBedrockFiles(slug: String, title: String) {
        if (slug.isBlank()) { toast("У элемента нет страницы загрузки"); return }
        toast("Ищем файлы дополнения…")
        Thread {
            try {
                val conn = (URL("https://mcpedl.com/" + slug + "/").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12000; readTimeout = 25000; instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                }
                val html = conn.inputStream.bufferedReader().use { it.readText() }.replace("\\u002F", "/")
                conn.disconnect()
                val regex = Regex("\"(https://edge\\.mcpedl\\.com/files/[^\"\\\\]+)\"(?:,\"(\\d{4}-\\d\\d-\\d\\dT[^\"]*)\")?")
                val links = regex.findAll(html).map { it.groupValues[1] }.distinct().map { address ->
                    val name = try { java.net.URLDecoder.decode(address.substringAfterLast('/').replace("+", "%2B"), "UTF-8") } catch (_: Exception) { address.substringAfterLast('/') }
                    name to address.replace(" ", "%20")
                }.filter { val n = it.first.lowercase(); n.endsWith(".mcpack") || n.endsWith(".mcaddon") || n.endsWith(".mcworld") || n.endsWith(".mctemplate") }.toList()
                runOnUiThread {
                    if (links.isEmpty()) {
                        android.app.AlertDialog.Builder(this).setTitle("Файл не найден")
                            .setMessage("Источник не предоставил прямой Bedrock-файл. Открой страницу автора и проверь доступные варианты.")
                            .setPositiveButton("ОТКРЫТЬ MCPEDL") { _, _ -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://mcpedl.com/" + slug + "/"))) }
                            .setNegativeButton("ЗАКРЫТЬ", null).show()
                    } else if (links.size == 1) {
                        android.app.AlertDialog.Builder(this).setTitle("Скачать " + title + "?")
                            .setMessage(links[0].first + "
Файл попадёт в библиотеку NEXORA.")
                            .setNegativeButton("ОТМЕНА", null)
                            .setPositiveButton("СКАЧАТЬ") { _, _ -> downloadFile(links[0].second) }.show()
                    } else {
                        android.app.AlertDialog.Builder(this).setTitle("Выбери файл • " + title)
                            .setItems(links.map { it.first }.toTypedArray()) { _, which -> downloadFile(links[which].second) }
                            .setNegativeButton("ОТМЕНА", null).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { toast("Не удалось получить файлы: " + (e.message ?: "ошибка")) }
            }
        }.start()
    }


    private fun downloadDialog() {
        val field = EditText(this).apply {
            hint = "https://example.com/addon.mcpack"
            setSingleLine(true)
            setTextColor(pale)
            setHintTextColor(muted)
        }
        val wrap = vertical().apply { setPadding(dp(18), dp(8), dp(18), 0); addView(field) }
        android.app.AlertDialog.Builder(this).setTitle("Скачать контент")
            .setMessage("Вставь прямую HTTPS-ссылку на файл с любого сайта. NEXORA сохранит его в библиотеку; запуск и установка приложений из загрузок не выполняются.")
            .setView(wrap)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Скачать") { _, _ -> downloadFile(field.text.toString().trim()) }
            .show()
    }

    private fun downloadFile(address: String) {
        if (busy) { toast("Другая операция ещё выполняется"); return }
        val parsed = try { URL(address) } catch (_: Exception) { toast("Некорректная ссылка"); return }
        if (parsed.protocol != "https") { toast("Разрешены только безопасные HTTPS-ссылки"); return }
        busy = true
        toast("Загрузка началась. Не закрывай приложение до завершения.")
        Thread {
            var target: File? = null
            try {
                val connection = (parsed.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15000
                    readTimeout = 30000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "NEXORA-BEDROCK/0.3")
                }
                connection.connect()
                require(connection.responseCode in 200..299) { "Сервер ответил: HTTP ${connection.responseCode}" }
                val disposition = connection.getHeaderField("Content-Disposition").orEmpty()
                val fromHeader = Regex("filename=([^;]+)", RegexOption.IGNORE_CASE).find(disposition)?.groupValues?.getOrNull(1)?.trim()?.trim('"')
                val fromUrl = parsed.path.substringAfterLast('/').takeIf { it.isNotBlank() }
                val rawName = (fromHeader ?: fromUrl ?: "download.bin").substringAfterLast('/').trim()
                val clean = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val ext = clean.substringAfterLast('.', "").lowercase()
                require(clean.isNotBlank() && clean.length <= 180) { "Некорректное имя файла" }
                val dir = File(filesDir, "library").apply { mkdirs() }
                var file = File(dir, clean)
                var n = 1
                while (file.exists()) { file = File(dir, "${clean.substringBeforeLast('.', clean)}_${n++}.$ext") }
                target = file
                connection.inputStream.use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(65536)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= 512L * 1024 * 1024) { "Максимальный размер файла — 512 МБ" }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                connection.disconnect()
                runOnUiThread { busy = false; toast("Скачано: ${file.name}"); render() }
            } catch (e: Exception) {
                target?.delete()
                runOnUiThread { busy = false; toast(e.message ?: "Не удалось скачать файл") }
            }
        }.start()
    }

    private fun isFavorite(file: File): Boolean =
        getSharedPreferences("nexora_library", MODE_PRIVATE).getStringSet("favorites", emptySet())?.contains(file.name) == true

    private fun toggleFavorite(file: File) {
        val prefs = getSharedPreferences("nexora_library", MODE_PRIVATE)
        val items = prefs.getStringSet("favorites", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (!items.add(file.name)) items.remove(file.name)
        prefs.edit().putStringSet("favorites", items).apply()
        toast(if (file.name in items) "Добавлено в избранное" else "Удалено из избранного")
    }


    private fun skins() {
        addHeading("СКИНЫ", "Импортируй PNG и выбери любимый образ для профиля NEXORA.")
        body.addView(action("＋ ИМПОРТИРОВАТЬ PNG-СКИН", true) { chooseFile() })
        val prefs = getSharedPreferences("nexora_profile", MODE_PRIVATE)
        importedFiles().filter { it.extension.equals("png", true) }.forEach { file ->
            val row = horizontal().apply { background = getDrawable(R.drawable.nexora_glass); setPadding(dp(10), dp(6), dp(6), dp(6)) }
            row.addView(text(file.name, 13f, pale, true), LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(action(if (prefs.getString("skin", null) == file.name) "ВЫБРАН" else "ВЫБРАТЬ") {
                prefs.edit().putString("skin", file.name).apply()
                toast("Скин выбран для профиля NEXORA"); render()
            })
            body.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        }
        body.addView(text("PNG сохраняется в библиотеке. Чтобы применить его в игре, открой импортированный файл через Minecraft и подтверди импорт в самой игре.", 11f, muted))
    }

    private fun favorites() {
        addHeading("ИЗБРАННОЕ", "Быстрый доступ к любимым дополнениям, мирам и скинам.")
        val names = getSharedPreferences("nexora_library", MODE_PRIVATE).getStringSet("favorites", emptySet()) ?: emptySet()
        val files = importedFiles().filter { it.name in names }
        showFiles(files)
        if (files.isEmpty()) body.addView(text("Нажимай ☆ рядом с файлом, чтобы добавить его сюда.", 12f, muted))
    }


    // Java profile workspaces: launcher-managed folders, independent of the installed Bedrock app.
    private fun profilesRoot() = File(filesDir, "java_profiles").apply { mkdirs() }
    private fun activeProfileName(): String {
        val prefs = getSharedPreferences("nexora_java_profiles", MODE_PRIVATE)
        val saved = prefs.getString("active", null)
        val names = profilesRoot().listFiles()?.filter { it.isDirectory }?.map { it.name }.orEmpty()
        return if (saved != null && saved in names) saved else names.firstOrNull() ?: "Default"
    }
    private fun safeProfileName(value: String): String =
        value.trim().replace(Regex("[^A-Za-z0-9 _.-]"), "").take(32).trim().ifBlank { "Profile" }

    private fun profilesPage() {
        addHeading("JAVA PROFILES", "Изолированные папки сборок, модов и ресурсов. Они не меняют установленный Minecraft Bedrock.")
        val active = activeProfileName()
        val hero = vertical().apply {
            background = shape(Color.argb(220, 18, 45, 34), green, 13)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            addView(text("АКТИВНЫЙ ПРОФИЛЬ", 10f, pale, true))
            addView(text(active, 21f, Color.WHITE, true))
            addView(text("Файлы профиля хранятся отдельно в приложении NEXORA.", 10f, pale))
        }
        body.addView(hero, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        body.addView(action("＋  СОЗДАТЬ ПРОФИЛЬ", true) { createJavaProfile() })
        body.addView(action("＋  ДОБАВИТЬ JAR / ZIP ИЗ БИБЛИОТЕКИ") { addLibraryFilesToProfile() })
        body.addView(action("РАСПАКОВАТЬ MRPACK / ZIP В ПРОФИЛЬ") { extractLibraryArchive() })
        body.addView(action("⇧  ЭКСПОРТИРОВАТЬ ПРОФИЛЬ В ZIP") { exportJavaProfile() })
        val dirs = profilesRoot().listFiles()?.filter { it.isDirectory }?.sortedBy { it.name.lowercase() }.orEmpty()
        body.addView(text("МОИ ПРОФИЛИ • ${dirs.size}", 11f, green, true).apply { setPadding(0, dp(12), 0, dp(5)) })
        dirs.forEach { dir ->
            val files = dir.listFiles()?.filter { it.isFile }.orEmpty()
            val row = vertical().apply {
                background = getDrawable(R.drawable.nexora_glass)
                setPadding(dp(10), dp(8), dp(10), dp(8))
            }
            row.addView(text(dir.name + if (dir.name == active) "  •  АКТИВЕН" else "", 14f, pale, true))
            row.addView(text("${files.size} файлов • ${formatSize(files.sumOf { it.length() })}", 10f, muted))
            val actions = horizontal()
            if (dir.name != active) actions.addView(action("ВЫБРАТЬ", true) {
                getSharedPreferences("nexora_java_profiles", MODE_PRIVATE).edit().putString("active", dir.name).apply()
                toast("Активен профиль: ${dir.name}"); render()
            })
            actions.addView(action("ФАЙЛЫ") { showProfileFiles(dir) })
            if (dir.name != "Default") actions.addView(action("УДАЛИТЬ") {
                android.app.AlertDialog.Builder(this).setTitle("Удалить профиль?")
                    .setMessage("Все файлы профиля «${dir.name}» будут удалены.")
                    .setNegativeButton("Отмена", null).setPositiveButton("Удалить") { _, _ ->
                        dir.deleteRecursively()
                        if (active == dir.name) getSharedPreferences("nexora_java_profiles", MODE_PRIVATE).edit().remove("active").apply()
                        render()
                    }.show()
            })
            row.addView(actions)
            body.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        }
        if (dirs.isEmpty()) body.addView(text("Создай профиль, чтобы начать собирать собственную Java-сборку.", 11f, muted))
        body.addView(text("Важно: профили сейчас управляют файлами и архивами. Для запуска Java Minecraft на Android ещё требуется отдельный совместимый runtime и игровой движок; NEXORA не выдаёт файловый профиль за готовый запускатель Java.", 10f, muted))
    }

    private fun createJavaProfile() {
        val field = EditText(this).apply { hint = "Например: Survival 1.21.1"; setSingleLine(true); setTextColor(pale) }
        android.app.AlertDialog.Builder(this).setTitle("Новый Java-профиль").setView(field)
            .setNegativeButton("Отмена", null).setPositiveButton("Создать") { _, _ ->
                val name = safeProfileName(field.text.toString())
                val dir = File(profilesRoot(), name)
                if (dir.exists()) toast("Профиль с таким названием уже есть")
                else {
                    dir.mkdirs()
                    getSharedPreferences("nexora_java_profiles", MODE_PRIVATE).edit().putString("active", name).apply()
                    toast("Создан профиль: $name"); render()
                }
            }.show()
    }

    private fun addLibraryFilesToProfile() {
        val files = importedFiles().filter { it.extension.lowercase() in listOf("jar", "zip", "mrpack") }
        if (files.isEmpty()) { toast("Сначала импортируй JAR, ZIP или MRPACK в библиотеку"); return }
        val labels = files.map { it.name }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Добавить в профиль")
            .setItems(labels) { _, which ->
                val source = files[which]
                val destDir = File(profilesRoot(), activeProfileName()).apply { mkdirs() }
                val dest = File(destDir, source.name)
                try {
                    source.inputStream().use { input -> dest.outputStream().use { output -> input.copyTo(output) } }
                    toast("Добавлено в ${activeProfileName()}: ${source.name}"); render()
                } catch (e: Exception) { toast("Ошибка копирования: ${e.message}") }
            }.show()
    }

    private fun showProfileFiles(dir: File) {
        val files = dir.listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() }.orEmpty()
        val labels = files.map { "${it.name} • ${formatSize(it.length())}" }.toTypedArray()
        if (files.isEmpty()) { toast("Профиль пока пуст"); return }
        android.app.AlertDialog.Builder(this).setTitle(dir.name).setItems(labels) { _, which ->
            val file = files[which]
            android.app.AlertDialog.Builder(this).setTitle(file.name)
                .setMessage("${formatSize(file.length())}
${file.absolutePath}")
                .setPositiveButton("Удалить") { _, _ -> file.delete(); render() }
                .setNegativeButton("Закрыть", null).show()
        }.show()
    }

    private fun extractLibraryArchive() {
        val archives = importedFiles().filter { it.extension.lowercase() in listOf("zip", "mrpack") }
        if (archives.isEmpty()) { toast("Импортируй .mrpack или .zip в библиотеку"); return }
        android.app.AlertDialog.Builder(this).setTitle("Распаковать в ${activeProfileName()}")
            .setItems(archives.map { it.name }.toTypedArray()) { _, which ->
                val archive = archives[which]
                val target = File(profilesRoot(), activeProfileName()).apply { mkdirs() }
                try {
                    var total = 0L
                    ZipInputStream(archive.inputStream().buffered()).use { zip ->
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            val out = File(target, entry.name).canonicalFile
                            require(out.path.startsWith(target.canonicalPath + File.separator) || out == target) { "Недопустимый путь в архиве" }
                            if (entry.isDirectory) out.mkdirs() else {
                                out.parentFile?.mkdirs()
                                out.outputStream().use { output ->
                                    val buffer = ByteArray(32768)
                                    while (true) {
                                        val n = zip.read(buffer)
                                        if (n < 0) break
                                        total += n
                                        require(total <= 512L * 1024 * 1024) { "Архив превышает лимит 512 МБ" }
                                        output.write(buffer, 0, n)
                                    }
                                }
                            }
                            zip.closeEntry()
                        }
                    }
                    toast("Архив распакован в профиль ${activeProfileName()}"); render()
                } catch (e: Exception) { toast("Не удалось распаковать: ${e.message}") }
            }.show()
    }

    private fun exportJavaProfile() {
        val name = activeProfileName()
        val dir = File(profilesRoot(), name)
        if (!dir.exists()) dir.mkdirs()
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/zip"
            putExtra(Intent.EXTRA_TITLE, "NEXORA-$name.zip")
        }, 103)
    }

    private fun writeProfileZip(uri: Uri, name: String) {
        val dir = File(profilesRoot(), name)
        try {
            contentResolver.openOutputStream(uri)?.use { raw ->
                ZipOutputStream(raw).use { zip ->
                    zip.putNextEntry(ZipEntry("nexora-profile.txt"))
                    zip.write(("NEXORA Java profile: $name
Created by NEXORA BEDROCK").toByteArray())
                    zip.closeEntry()
                    dir.listFiles()?.filter { it.isFile }?.forEach { file ->
                        zip.putNextEntry(ZipEntry(file.name))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            } ?: throw IllegalStateException("Не удалось открыть файл назначения")
            toast("Профиль экспортирован: $name")
        } catch (e: Exception) { toast("Ошибка экспорта: ${e.message}") }
    }

    private fun versions() {
        addHeading("ВЕРСИИ MINECRAFT", "Проверка установленной версии и переход к официальному обновлению.")
        val installed = version()
        val panel = vertical()
        panel.addView(text("УСТАНОВЛЕННАЯ ВЕРСИЯ", 11f, muted, true))
        panel.addView(text(installed ?: "Minecraft Bedrock не обнаружен", 22f, green, true))
        panel.addView(text("NEXORA определяет версию установленной игры. Установка или откат игровых APK из сторонних источников здесь не выполняются: это может повредить данные миров и нарушить безопасность.", 12f, pale))
        card(panel)
        body.addView(action("ОТКРЫТЬ ОФИЦИАЛЬНУЮ СТРАНИЦУ MINECRAFT", true) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$game")))
            } catch (_: Exception) {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$game")))
            }
        })
        body.addView(text("Выбор версий будет доступен для контента и совместимых сборок. Саму игру Android обновляет через официальный магазин.", 11f, muted))
    }


    private var javaProjectType = "mod"
    private var javaLoader = ""
    private var javaGameVersion = ""

    private fun javaSettingsPage() {
        addHeading("НАСТРОЙКИ JAVA", "Параметры профиля NEXORA. Они сохраняются отдельно и будут передаваться игровому движку после его интеграции.")
        val prefs = getSharedPreferences("nexora_java_game_settings", MODE_PRIVATE)
        val panel = vertical().apply {
            background = getDrawable(R.drawable.nexora_glass)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        fun slider(label: String, key: String, min: Int, max: Int, default: Int, suffix: String = "") {
            val row = horizontal()
            val value = text("", 11f, green, true)
            row.addView(text(label, 12f, pale, true), LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(value)
            panel.addView(row)
            val seek = SeekBar(this).apply {
                this.max = max - min
                progress = (prefs.getInt(key, default).coerceIn(min, max) - min)
                progressTintList = ColorStateList.valueOf(green)
                thumbTintList = ColorStateList.valueOf(green)
            }
            fun show(v: Int) { value.text = "$v$suffix" }
            show(seek.progress + min)
            seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val v = progress + min
                    show(v)
                    if (fromUser) prefs.edit().putInt(key, v).apply()
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
            panel.addView(seek, LinearLayout.LayoutParams(-1, dp(36)))
        }
        fun toggle(label: String, key: String, default: Boolean) {
            panel.addView(CheckBox(this).apply {
                text = label
                setTextColor(Color.WHITE)
                buttonTintList = ColorStateList.valueOf(green)
                isChecked = prefs.getBoolean(key, default)
                setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }
            })
        }
        panel.addView(text("ГРАФИКА", 12f, green, true).apply { setPadding(0, dp(5), 0, dp(4)) })
        slider("Поле зрения (FOV)", "fov", 30, 110, 70)
        slider("Дальность прорисовки", "render_distance", 2, 32, 12, " чанков")
        slider("Максимум FPS", "max_fps", 30, 240, 120)
        slider("Масштаб интерфейса", "gui_scale", 0, 4, 0)
        slider("Яркость / гамма", "gamma", 0, 100, 50, "%")
        panel.addView(text("ЭФФЕКТЫ И ПРОИЗВОДИТЕЛЬНОСТЬ", 12f, green, true).apply { setPadding(0, dp(8), 0, dp(4)) })
        toggle("Вертикальная синхронизация (VSync)", "vsync", true)
        toggle("Частицы", "particles", true)
        toggle("Облака", "clouds", true)
        toggle("Сглаживание интерфейса", "smooth_ui", true)
        toggle("Автоматически выбирать оптимальную графику", "auto_graphics", false)
        panel.addView(text("УПРАВЛЕНИЕ", 12f, green, true).apply { setPadding(0, dp(8), 0, dp(4)) })
        slider("Чувствительность мыши / касания", "sensitivity", 1, 200, 100, "%")
        toggle("Инвертировать ось Y", "invert_y", false)
        toggle("Показывать экранные кнопки", "touch_controls", true)
        panel.addView(text("ПАМЯТЬ И JVM", 12f, green, true).apply { setPadding(0, dp(8), 0, dp(4)) })
        slider("Память Java (RAM)", "memory_mb", 512, 8192, 2048, " МБ")
        val jvmArgs = EditText(this).apply {
            hint = "-XX:+UseG1GC -Dfile.encoding=UTF-8"
            setText(prefs.getString("jvm_args", ""))
            setTextColor(pale); setHintTextColor(muted); textSize = 11f
            minLines = 2; maxLines = 4
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = getDrawable(R.drawable.nexora_glass)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        panel.addView(text("ДОПОЛНИТЕЛЬНЫЕ JVM-АРГУМЕНТЫ", 10f, muted, true))
        panel.addView(jvmArgs, LinearLayout.LayoutParams(-1, dp(70)).apply { topMargin = dp(4) })
        panel.addView(action("СОХРАНИТЬ JVM-АРГУМЕНТЫ", true) {
            val args = jvmArgs.text.toString().trim()
            if (args.length > 2000 || args.contains("\u0000")) toast("Слишком длинные или недопустимые аргументы")
            else { prefs.edit().putString("jvm_args", args).apply(); toast("Параметры JVM сохранены") }
        }, LinearLayout.LayoutParams(-1, dp(40)).apply { topMargin = dp(5) })
        body.addView(panel, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        body.addView(action("↶  СБРОСИТЬ НАСТРОЙКИ", true) {
            android.app.AlertDialog.Builder(this).setTitle("Сбросить настройки Java?")
                .setMessage("Все параметры вернутся к значениям по умолчанию.")
                .setNegativeButton("Отмена", null).setPositiveButton("Сбросить") { _, _ ->
                    prefs.edit().clear().apply()
                    render()
                }.show()
        }, LinearLayout.LayoutParams(-1, dp(42)))
        body.addView(action("←  НАЗАД К JAVA", false) { tab = "JAVA"; render() },
            LinearLayout.LayoutParams(-1, dp(40)).apply { topMargin = dp(6) })
        body.addView(text("Пока это сохранённый профиль настроек NEXORA: текущая сборка ещё не применяет эти значения к Minecraft Java, поскольку игровой движок и запуск JVM находятся в разработке.", 10f, muted))
    }

    private fun javaCatalog() {
        addHeading("JAVA EDITION", "Java-каталог, профили и управление Android JRE.")
        body.addView(action("⚙  НАСТРОЙКИ JAVA", true) { tab = "JAVA_SETTINGS"; render() },
            LinearLayout.LayoutParams(-1, dp(42)).apply { bottomMargin = dp(8) })
        val runtimePanel = vertical().apply {
            background = getDrawable(R.drawable.nexora_glass)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        runtimePanel.addView(text("JAVA RUNTIME MANAGER", 14f, green, true))
        runtimePanel.addView(text("Импортируй Android OpenJDK .tar.xz для архитектуры своего устройства. Runtime хранится отдельно от APK.", 10f, pale))
        runtimePanel.addView(action("＋  ИМПОРТИРОВАТЬ JRE (.tar.xz)", true) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/x-xz", "application/octet-stream"))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, 104)
        }, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(7) })
        val runtimes = JavaRuntimeManager.list(this)
        runtimePanel.addView(text("УСТАНОВЛЕННЫЕ RUNTIME • ${runtimes.size}", 10f, green, true).apply {
            setPadding(0, dp(8), 0, dp(3))
        })
        if (runtimes.isEmpty()) {
            runtimePanel.addView(text("Пока нет установленной Java-среды.", 10f, muted))
        } else {
            runtimes.forEach { runtime ->
                val row = horizontal().apply { gravity = Gravity.CENTER_VERTICAL }
                row.addView(text("Java ${runtime.version} • ${runtime.architecture}", 11f, pale, true),
                    LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(action("УДАЛИТЬ") {
                    android.app.AlertDialog.Builder(this).setTitle("Удалить Java Runtime?")
                        .setMessage("Java ${runtime.version} • ${runtime.architecture}")
                        .setNegativeButton("Отмена", null).setPositiveButton("Удалить") { _, _ ->
                            try {
                                JavaRuntimeManager.remove(this, runtime.directory.name)
                                toast("Runtime удалён")
                                render()
                            } catch (e: Exception) { toast("Ошибка удаления: ${e.message}") }
                        }.show()
                })
                runtimePanel.addView(row)
            }
        }
        body.addView(runtimePanel, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

        val versionPanel = vertical().apply {
            background = getDrawable(R.drawable.nexora_glass)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        versionPanel.addView(text("ОФИЦИАЛЬНЫЕ ВЕРСИИ MINECRAFT JAVA", 14f, green, true))
        versionPanel.addView(text("Каталог Release и Snapshot из официального манифеста Mojang.", 10f, pale))
        versionPanel.addView(action("↻  ОБНОВИТЬ СПИСОК ВЕРСИЙ", true) {
            loadOfficialJavaVersions(versionPanel)
        }, LinearLayout.LayoutParams(-1, dp(40)).apply { topMargin = dp(6) })
        body.addView(versionPanel, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        loadOfficialJavaVersions(versionPanel)

        val intro = vertical()
        intro.addView(text("MODRINTH • JAVA HUB", 16f, Color.WHITE, true))
        intro.addView(text("Выбирай тип контента, загрузчик и версию игры. NEXORA найдёт совместимые проекты и сохранит выбранный файл в библиотеку. Файлы JAR/ZIP не запускаются на Android.", 11f, pale))
        card(intro)

        val prefs = getSharedPreferences("nexora_java", MODE_PRIVATE)
        val typeLabels = listOf("Моды", "Ресурспаки", "Шейдеры", "Модпаки")
        val typeValues = listOf("mod", "resourcepack", "shader", "modpack")
        val typeSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, typeLabels)
            setSelection(typeValues.indexOf(prefs.getString("type", "mod")).coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) {}
                override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                    javaProjectType = typeValues[position]
                    prefs.edit().putString("type", javaProjectType).apply()
                }
            }
        }
        body.addView(text("ТИП КОНТЕНТА", 10f, green, true))
        body.addView(typeSpinner, LinearLayout.LayoutParams(-1, dp(42)).apply { bottomMargin = dp(5) })

        val loaderLabels = listOf("Любой загрузчик", "Fabric", "Forge", "NeoForge", "Quilt")
        val loaderValues = listOf("", "fabric", "forge", "neoforge", "quilt")
        val loaderSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, loaderLabels)
            setSelection(loaderValues.indexOf(prefs.getString("loader", "")).coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) {}
                override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                    javaLoader = loaderValues[position]
                    prefs.edit().putString("loader", javaLoader).apply()
                }
            }
        }
        body.addView(text("ЗАГРУЗЧИК", 10f, green, true))
        body.addView(loaderSpinner, LinearLayout.LayoutParams(-1, dp(42)).apply { bottomMargin = dp(5) })

        val gameVersion = EditText(this).apply {
            hint = "Версия Minecraft Java (например, 1.21.1)"
            setSingleLine(true); setTextSize(12f); setTextColor(pale); setHintTextColor(muted)
            setText(prefs.getString("game_version", ""))
            background = getDrawable(R.drawable.nexora_glass)
            setPadding(dp(12), dp(4), dp(12), dp(4))
        }
        body.addView(text("ВЕРСИЯ ИГРЫ — НЕОБЯЗАТЕЛЬНО", 10f, green, true))
        body.addView(gameVersion, LinearLayout.LayoutParams(-1, dp(42)).apply { bottomMargin = dp(6) })

        val query = EditText(this).apply {
            hint = "Поиск: Sodium, Iris, Faithful..."
            setSingleLine(true); setTextColor(pale); setHintTextColor(muted)
            background = getDrawable(R.drawable.nexora_glass)
            setPadding(dp(12), dp(4), dp(12), dp(4))
        }
        body.addView(query, LinearLayout.LayoutParams(-1, dp(42)).apply { bottomMargin = dp(6) })
        body.addView(action("⌕  НАЙТИ НА MODRINTH", true) {
            javaGameVersion = gameVersion.text.toString().trim()
            prefs.edit().putString("game_version", javaGameVersion).apply()
            searchModrinth(query.text.toString().trim())
        }, LinearLayout.LayoutParams(-1, dp(42)))
        body.addView(action("ОТКРЫТЬ CURSEFORGE") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.curseforge.com/minecraft")))
        }, LinearLayout.LayoutParams(-1, dp(40)))
        body.addView(text("Профили Forge/Fabric/NeoForge здесь используются как фильтры совместимости каталога. Установка Java runtime и запуск Java-игр требуют отдельного игрового окружения.", 10f, muted))
    }

    private fun loadOfficialJavaVersions(target: LinearLayout) {
        target.removeViews(3, (target.childCount - 3).coerceAtLeast(0))
        target.addView(text("Загружаем официальный список…", 10f, muted))
        Thread {
            try {
                val versions = JavaVersionCatalog.latest()
                runOnUiThread {
                    if (tab != "JAVA") return@runOnUiThread
                    target.removeViews(3, (target.childCount - 3).coerceAtLeast(0))
                    target.addView(text("НАЙДЕНО ВЕРСИЙ: ${versions.size}", 10f, green, true))
                    versions.forEach { version ->
                        val row = horizontal().apply { gravity = Gravity.CENTER_VERTICAL }
                        val kind = if (version.type == "release") "RELEASE" else "SNAPSHOT"
                        row.addView(text("${version.id}  •  $kind", 11f, pale, true),
                            LinearLayout.LayoutParams(0, -2, 1f))
                        row.addView(action("ВЫБРАТЬ") {
                            inspectOfficialJavaVersion(version)
                        })
                        target.addView(row, LinearLayout.LayoutParams(-1, dp(38)))
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (tab == "JAVA") {
                        target.removeViews(3, (target.childCount - 3).coerceAtLeast(0))
                        target.addView(text("Не удалось получить манифест: ${e.message ?: "ошибка сети"}", 10f, Color.rgb(255, 170, 120)))
                    }
                }
            }
        }.start()
    }

    private fun inspectOfficialJavaVersion(version: JavaVersionCatalog.Version) {
        Thread {
            try {
                val metadata = JavaVersionCatalog.metadata(version)
                val downloads = metadata.optJSONObject("downloads")
                val client = downloads?.optJSONObject("client")
                val clientUrl = client?.optString("url").orEmpty()
                val size = client?.optLong("size", 0L) ?: 0L
                val libraries = metadata.optJSONArray("libraries")?.length() ?: 0
                val assets = metadata.optJSONObject("assetIndex")?.optString("id") ?: "не указан"
                getSharedPreferences("nexora_java", MODE_PRIVATE).edit()
                    .putString("selected_official_version", version.id)
                    .putString("selected_official_version_type", version.type)
                    .putString("selected_official_version_metadata", version.url)
                    .apply()
                runOnUiThread {
                    if (tab != "JAVA") return@runOnUiThread
                    val details = "Тип: ${version.type.uppercase()}\nДата: ${version.releaseTime}\nБиблиотек: $libraries\nAsset index: $assets\nРазмер client.jar: ${if (size > 0) "%.1f МБ".format(size / 1048576.0) else "не указан"}\n\nВерсия сохранена как выбранная."
                    val installed = JavaGameFiles.installedClient(this, version.id)
                    val prefs = getSharedPreferences("nexora_java", MODE_PRIVATE)
                    val librariesReady = prefs.getBoolean("java_libraries_${version.id}", false)
                    val assetsReady = prefs.getBoolean("java_assets_${version.id}", false)
                    val indexId = metadata.optJSONObject("assetIndex")?.optString("id").orEmpty()
                    val indexReady = indexId.isNotBlank() && File(filesDir, "java_versions/${version.id}/assets/indexes/$indexId.json").isFile
                    val statusText = "Client JAR: ${if (installed != null) "готов" else "не загружен"}" +
                        "\nБиблиотеки: ${if (librariesReady) "загружены" else "не загружены"}" +
                        "\nAsset index: ${if (indexReady) "готов" else "не загружен"}" +
                        "\nAssets: ${if (assetsReady) "загружены" else "не загружены"}"
                    val nextAction = when {
                        installed == null -> "СКАЧАТЬ CLIENT.JAR"
                        !librariesReady -> "СКАЧАТЬ БИБЛИОТЕКИ"
                        !indexReady -> "СКАЧАТЬ ASSET INDEX"
                        !assetsReady -> "СКАЧАТЬ ASSETS"
                        else -> "ФАЙЛЫ ЗАГРУЖЕНЫ"
                    }
                    val dialog = android.app.AlertDialog.Builder(this)
                        .setTitle("Minecraft Java ${version.id}")
                        .setMessage(details + "\n\n" + statusText)
                        .setNegativeButton("Закрыть", null)
                        .setNeutralButton("Копировать URL") { _, _ ->
                            if (clientUrl.startsWith("https://")) {
                                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Minecraft client.jar", clientUrl))
                                toast("URL скопирован")
                            } else toast("Ссылка client.jar отсутствует")
                        }
                        .setPositiveButton(nextAction, null)
                        .create()
                    dialog.setOnShowListener {
                        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).apply {
                            isEnabled = nextAction != "ФАЙЛЫ ЗАГРУЖЕНЫ"
                            setOnClickListener {
                                isEnabled = false
                                text = "ЗАГРУЗКА…"
                                toast("Загружаем файлы Minecraft ${version.id}…")
                                Thread {
                                    try {
                                        val result = when {
                                            installed == null -> {
                                                val file = JavaGameFiles.downloadClient(this@MainActivity, version.id, metadata)
                                                "Client JAR готов: ${file.length() / 1048576} МБ"
                                            }
                                            !librariesReady -> {
                                                val summary = JavaGameFiles.downloadLibraries(this@MainActivity, version.id, metadata)
                                                prefs.edit().putBoolean("java_libraries_${version.id}", true).apply()
                                                "Библиотеки: ${summary.downloaded} скачано, ${summary.skipped} уже проверено"
                                            }
                                            !indexReady -> {
                                                val file = JavaGameFiles.downloadAssetIndex(this@MainActivity, version.id, metadata)
                                                "Asset index загружен: ${file.length() / 1024} КБ"
                                            }
                                            !assetsReady -> {
                                                val summary = JavaGameFiles.downloadAssets(this@MainActivity, version.id, metadata)
                                                prefs.edit().putBoolean("java_assets_${version.id}", true).apply()
                                                "Assets: ${summary.downloaded} скачано, ${summary.skipped} уже проверено"
                                            }
                                            else -> "Файлы уже загружены"
                                        }
                                        runOnUiThread {
                                            if (!isFinishing) {
                                                toast(result)
                                                dialog.dismiss()
                                                inspectOfficialJavaVersion(version)
                                            }
                                        }
                                    } catch (e: Exception) {
                                        runOnUiThread {
                                            if (!isFinishing) {
                                                toast("Ошибка загрузки: ${e.message ?: "ошибка"}")
                                                isEnabled = true
                                                text = "ПОВТОРИТЬ"
                                            }
                                        }
                                    }
                                }.start()
                            }
                        }
                    }
                    dialog.show()
                }
            } catch (e: Exception) {
                runOnUiThread { toast("Не удалось прочитать версию: ${e.message ?: "ошибка"}") }
            }
        }.start()
    }

    private fun searchModrinth(term: String) {
        if (term.isBlank()) { toast("Введи название проекта"); return }
        Thread {
            try {
                val prefs = getSharedPreferences("nexora_java", MODE_PRIVATE)
                val type = prefs.getString("type", "mod") ?: "mod"
                val loader = prefs.getString("loader", "") ?: ""
                val gameVersion = prefs.getString("game_version", "")?.trim().orEmpty()
                val facets = org.json.JSONArray().put(org.json.JSONArray().put("project_type:$type"))
                if (loader.isNotBlank()) facets.put(org.json.JSONArray().put("categories:$loader"))
                if (gameVersion.isNotBlank()) facets.put(org.json.JSONArray().put("versions:$gameVersion"))
                val encodedFacets = URLEncoder.encode(facets.toString(), "UTF-8")
                val encoded = URLEncoder.encode(term, "UTF-8")
                val url = URL("https://api.modrinth.com/v2/search?query=$encoded&facets=$encodedFacets&limit=12")
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12000; readTimeout = 20000
                    setRequestProperty("User-Agent", "NEXORA/0.8.0 (Android launcher)")
                }
                val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val hits = json.getJSONArray("hits")
                runOnUiThread {
                    if (tab != "JAVA") return@runOnUiThread
                    body.addView(text("РЕЗУЛЬТАТЫ: ${hits.length()} • ${type.uppercase()}", 13f, green, true))
                    for (i in 0 until hits.length()) {
                        val item = hits.getJSONObject(i)
                        val id = item.optString("project_id")
                        val title = item.optString("title", "Без названия")
                        val desc = item.optString("description", "")
                        val projectType = item.optString("project_type", "project")
                        val downloads = item.optLong("downloads", 0L)
                        val row = vertical().apply {
                            background = getDrawable(R.drawable.nexora_glass)
                            setPadding(dp(9), dp(7), dp(9), dp(7))
                        }
                        row.addView(text(title, 13f, pale, true))
                        row.addView(text("${projectType.uppercase()} • ${downloads} загрузок • $desc", 9f, muted))
                        row.addView(action("СКАЧАТЬ ПОСЛЕДНЮЮ ВЕРСИЮ", true) { downloadModrinth(id, title) })
                        body.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(5) })
                    }
                    if (hits.length() == 0) body.addView(text("Ничего не найдено. Попробуй убрать фильтр загрузчика или версии.", 11f, muted))
                }
                connection.disconnect()
            } catch (e: Exception) {
                runOnUiThread { toast("Modrinth недоступен: ${e.message ?: "ошибка сети"}") }
            }
        }.start()
    }

    private fun downloadModrinth(projectId: String, title: String) {
        if (busy) { toast("Подожди завершения текущей загрузки"); return }
        Thread {
            try {
                val url = URL("https://api.modrinth.com/v2/project/$projectId/version")
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12000; readTimeout = 20000
                    setRequestProperty("User-Agent", "NEXORA/0.7.0 (Android launcher)")
                }
                val versions = org.json.JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
                require(versions.length() > 0) { "У проекта пока нет опубликованных версий" }
                val files = versions.getJSONObject(0).getJSONArray("files")
                require(files.length() > 0) { "Файл загрузки не найден" }
                val file = files.getJSONObject(0)
                val address = file.getString("url")
                val name = file.optString("filename", "$title.jar")
                runOnUiThread { toast("Загружаем $name…") }
                downloadFile(address)
                connection.disconnect()
            } catch (e: Exception) {
                runOnUiThread { toast("Не удалось получить файл: ${e.message ?: "ошибка"}") }
            }
        }.start()
    }


    private fun settings() {
        addHeading("НАСТРОЙКИ", "NEXORA BEDROCK • 0.8.1")
        val prefs = getSharedPreferences("nexora_profile", MODE_PRIVATE)
        val profile = vertical()
        profile.addView(text("ПРОФИЛЬ ЛАУНЧЕРА", 15f, green, true))
        val nick = EditText(this).apply {
            hint = "Твой ник в NEXORA"
            setSingleLine(true); setTextColor(pale); setHintTextColor(muted)
            setText(prefs.getString("nickname", "Player"))
            background = getDrawable(R.drawable.nexora_glass)
            setPadding(dp(12), dp(4), dp(12), dp(4))
        }
        profile.addView(nick, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(6) })
        profile.addView(action("СОХРАНИТЬ НИК", true) {
            val value = nick.text.toString().trim()
            if (value.isBlank() || value.length > 16) toast("Ник должен содержать от 1 до 16 символов")
            else { prefs.edit().putString("nickname", value).apply(); toast("Ник NEXORA сохранён") }
        })
        val selectedSkin = prefs.getString("skin", null)
        profile.addView(text("Выбранный скин: ${selectedSkin ?: "не выбран"}", 11f, muted))
        profile.addView(action("ВЫБРАТЬ PNG-СКИН") { tab = "СКИНЫ"; render() })
        profile.addView(text("Ник и выбор скина сохраняются в профиле NEXORA. Имя Microsoft/Xbox и игровой скин применяются только официальными средствами Minecraft.", 11f, muted))
        card(profile)
        val box = vertical()
        box.addView(text("Minecraft: ${version() ?: "не найден"}", 14f, pale, true))
        box.addView(text("Хранилище: внутренняя библиотека приложения", 12f, muted))
        card(box)
        body.addView(action("ОТКРЫТЬ НАСТРОЙКИ MINECRAFT") {
            try { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$game"))) }
            catch (_: Exception) { toast("Настройки Minecraft недоступны") }
        })
        body.addView(action("ОЧИСТИТЬ ВРЕМЕННЫЙ КЭШ") {
            File(cacheDir, "imports").listFiles()?.forEach { it.delete() }
            toast("Временный кэш очищен")
        })
    }
    private fun chooseFile() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/octet-stream", "image/png"))
        }, 100)
    }
    private fun importedFiles(): List<File> =
        File(filesDir, "library").apply { mkdirs() }.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()
    private fun confirmDelete(file: File) {
        android.app.AlertDialog.Builder(this).setTitle("Удалить файл?").setMessage(file.name)
            .setNegativeButton("Отмена", null).setPositiveButton("Удалить") { _, _ -> file.delete(); render() }.show()
    }
    private fun openInMinecraft(file: File) {
        try {
            val staging = File(cacheDir, "imports").apply { mkdirs() }
            val shared = File(staging, file.name)
            file.inputStream().use { input -> shared.outputStream().use { output -> input.copyTo(output) } }
            val uri = Uri.parse("content://$packageName.imports/${Uri.encode(shared.name)}")
            startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeFor(file.extension)); setPackage(game)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri("NEXORA import", uri)
            })
        } catch (_: Exception) { toast("Не удалось передать файл Minecraft. Проверь, что игра установлена.") }
    }
    private fun mimeFor(ext: String) = when (ext.lowercase()) {
        "png" -> "image/png"
        "mcworld" -> "application/x-minecraft-world"
        "mcpack" -> "application/x-minecraft-resourcepack"
        "mcaddon" -> "application/x-minecraft-addon"
        else -> "application/octet-stream"
    }
    private fun launchGame() {
        val intent = packageManager.getLaunchIntentForPackage(game)
        if (intent == null) toast("Сначала установи Minecraft Bedrock.")
        else try { startActivity(intent) } catch (_: Exception) { toast("Не удалось открыть Minecraft.") }
    }
    private fun version(): String? = try { packageManager.getPackageInfo(game, 0).versionName } catch (_: Exception) { null }
    private fun formatSize(bytes: Long): String = if (bytes < 1024) "$bytes Б" else String.format("%.1f МБ", bytes / 1024f / 1024f)
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    override fun onDestroy() {
        try { musicPlayer?.release() } catch (_: Exception) {}
        musicPlayer = null
        musicPrepared = false
        super.onDestroy()
    }

    @Deprecated("Platform activity result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 104 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: "android-jre.tar.xz"
            if (busy) return
            busy = true
            Thread {
                try {
                    val runtime = JavaRuntimeManager.importTarXz(this, uri, name)
                    runOnUiThread {
                        busy = false
                        toast("Установлена Java ${runtime.version} • ${runtime.architecture}")
                        render()
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        busy = false
                        toast("Не удалось установить JRE: ${e.message ?: "ошибка"}")
                    }
                }
            }.start()
            return
        }
        if (requestCode == 103 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            writeProfileZip(uri, activeProfileName())
            return
        }
        if (requestCode == 101 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
            val title = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: "Моя песня"
            try { musicPlayer?.release() } catch (_: Exception) {}
            musicPlayer = null
            musicPrepared = false
            musicUri = uri
            musicTitle = title
            getSharedPreferences("nexora_music", MODE_PRIVATE).edit()
                .putString("uri", uri.toString()).putString("title", title).apply()
            render()
            toast("Трек сохранён: $title")
            return
        }
        if (requestCode != 100 || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        if (busy) return
        busy = true
        Thread {
            var temp: File? = null
            try {
                val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                } ?: "content"
                val ext = name.substringAfterLast('.', "").lowercase()
                require(ext in listOf("mcpack", "mcaddon", "mcworld", "png", "zip", "jar", "mrpack")) {
                    "Поддерживаются .mcpack, .mcaddon, .mcworld, .png, .zip, .jar и .mrpack"
                }
                val dir = File(filesDir, "library").apply { mkdirs() }
                val clean = name.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "content.$ext" }
                var destination = File(dir, clean)
                var index = 1
                while (destination.exists()) {
                    destination = File(dir, "${clean.substringBeforeLast('.', clean)}_$index.${clean.substringAfterLast('.', "bin")}")
                    index++
                }
                temp = destination
                contentResolver.openInputStream(uri).use { input ->
                    requireNotNull(input) { "Не удалось прочитать файл" }
                    destination.outputStream().use { output ->
                        val buffer = ByteArray(65536); var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= 512L * 1024 * 1024) { "Максимальный размер — 512 МБ" }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                runOnUiThread { busy = false; toast("Добавлено в библиотеку: ${destination.name}"); render() }
            } catch (e: Exception) {
                temp?.delete()
                runOnUiThread { busy = false; toast(e.message ?: "Ошибка импорта") }
            }
        }.start()
    }
}