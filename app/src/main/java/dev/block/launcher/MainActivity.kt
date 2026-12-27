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
    private var busy = false
    private var musicPlayer: MediaPlayer? = null
    private var musicPrepared = false
    private var musicUri: Uri? = null
    private var musicTitle = "Песня не выбрана"
    private var musicStatusView: TextView? = null
    private val bg = Color.rgb(13, 15, 18)
    private val surface = Color.argb(232, 23, 26, 31)
    private val surface2 = Color.argb(238, 32, 37, 43)
    private val green = Color.rgb(198, 255, 61)
    private val pale = Color.rgb(255, 255, 255)
    private val muted = Color.rgb(170, 178, 160)
    private val border = Color.rgb(48, 54, 61)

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
        val musicPrefs = getSharedPreferences("nexora_music", MODE_PRIVATE)
        musicUri = musicPrefs.getString("uri", null)?.let { Uri.parse(it) }
        musicTitle = musicPrefs.getString("title", "Песня не выбрана") ?: "Песня не выбрана"
        render()
    }
    override fun onSaveInstanceState(out: Bundle) {
        out.putString("tab", tab); super.onSaveInstanceState(out)
    }

    private fun render() {
        val root = vertical().apply {
            setBackgroundColor(bg)
            setPadding(dp(10), dp(7), dp(10), dp(7))
        }
        val topBar = horizontal().apply {
            background = shape(Color.rgb(17, 20, 24), Color.rgb(48, 58, 42), 14)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            gravity = Gravity.CENTER_VERTICAL
        }
        topBar.addView(text("⬡ NEXORA", 17f, green, true), LinearLayout.LayoutParams(dp(112), dp(42)))
        val primaryTabs = listOf("ОБЗОР" to "⌂", "ВЕРСИИ" to "▤", "JAVA ВЕРСИИ" to "☕", "КАТАЛОГ" to "✣", "НАСТРОЙКИ" to "⚙")
        primaryTabs.forEach { (item, symbol) ->
            topBar.addView(action("$symbol  $item", tab == item) {
                tab = item
                render()
            }, LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                leftMargin = dp(3); rightMargin = dp(3)
            })
        }
        lateinit var more: MaterialButton
        more = action("ЕЩЁ  ▾") {
            val popup = android.widget.PopupMenu(this, more)
            listOf(
                "ДОПОЛНЕНИЯ", "РЕСУРСЫ", "МИРЫ", "СКИНЫ", "СЕРВЕРЫ",
                "ИЗБРАННОЕ", "СБОРКИ", "ПРОФИЛИ", "JAVA", "МУЗЫКА"
            ).forEach { item -> popup.menu.add(item) }
            popup.setOnMenuItemClickListener { selected ->
                tab = selected.title.toString()
                render()
                true
            }
            popup.show()
        }
        topBar.addView(more, LinearLayout.LayoutParams(dp(82), dp(38)).apply { leftMargin = dp(4) })
        root.addView(topBar, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(6) })

        val status = horizontal().apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(7), dp(3))
        }
        status.addView(text(
            if (version() == null) "● BEDROCK НЕ ОБНАРУЖЕН" else "● BEDROCK ${version()}  •  NEXORA ${BuildConfig.VERSION_NAME}",
            9f, if (version() == null) Color.rgb(255, 190, 100) else green, true
        ))
        root.addView(status, LinearLayout.LayoutParams(-1, dp(22)))

        body = vertical()
        root.addView(ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            overScrollMode = android.view.View.OVER_SCROLL_NEVER
            addView(body)
        }, LinearLayout.LayoutParams(-1, 0, 1f))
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
            "JAVA ВЕРСИИ" -> javaVersionsPage()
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
        val prefs = getSharedPreferences("nexora_launcher", MODE_PRIVATE)
        var mode = prefs.getString("launch_mode", "java") ?: "java"
        var activeTarget = prefs.getString("active_target", "java") ?: "java"
        val installedBedrock = packageManager.getLaunchIntentForPackage(game) != null
        val wide = resources.configuration.screenWidthDp >= 700

        val page = horizontal().apply {
            gravity = Gravity.TOP
        }
        val mainColumn = vertical()
        val sideColumn = vertical()

        val hero = vertical().apply {
            background = getDrawable(R.drawable.nexora_hero)
            setPadding(dp(20), dp(17), dp(20), dp(16))
            elevation = dp(5).toFloat()
        }
        hero.addView(text("NEXORA  /  GAME HUB", 10f, green, true))
        hero.addView(text("ТВОЙ МИР.\nТВОИ ПРАВИЛА.", if (wide) 30f else 25f, Color.WHITE, true).apply {
            setShadowLayer(dp(7).toFloat(), 0f, 0f, Color.argb(110, 77, 166, 255))
            setPadding(0, dp(5), 0, dp(4))
        })
        hero.addView(text("ЕДИНЫЙ ЦЕНТР MINECRAFT JAVA И BEDROCK", 10f, Color.rgb(220, 228, 205), true))
        hero.addView(text(
            if (installedBedrock) "BEDROCK  •  УСТАНОВЛЕНА  •  ${version() ?: "ВЕРСИЯ ОПРЕДЕЛЯЕТСЯ"}"
            else "BEDROCK  •  НЕ УСТАНОВЛЕНА  •  ДОСТУПЕН GOOGLE PLAY",
            9f, if (installedBedrock) green else Color.rgb(255, 190, 100), true
        ).apply { setPadding(0, dp(10), 0, 0) })
        mainColumn.addView(hero, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })

        mainColumn.addView(text("ВЫБЕРИ ИГРОВОЙ РЕЖИМ", 11f, muted, true).apply {
            setPadding(dp(3), dp(2), 0, dp(5))
        })
        val modes = horizontal().apply {
            background = shape(Color.rgb(17, 20, 24), border, 13)
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        fun modeButton(label: String, value: String) {
            modes.addView(action(label, mode == value) {
                mode = value
                if (mode != "all") activeTarget = mode
                prefs.edit().putString("launch_mode", mode).putString("active_target", activeTarget).apply()
                render()
            }, LinearLayout.LayoutParams(0, dp(43), 1f).apply {
                leftMargin = dp(3); rightMargin = dp(3)
            })
        }
        modeButton("BEDROCK", "bedrock")
        modeButton("JAVA", "java")
        modeButton("ВСЁ СРАЗУ", "all")
        mainColumn.addView(modes, LinearLayout.LayoutParams(-1, dp(53)).apply { bottomMargin = dp(9) })

        val targetPanel = horizontal().apply {
            background = shape(Color.rgb(25, 32, 22), green, 13)
            setPadding(dp(12), dp(9), dp(10), dp(9))
            gravity = Gravity.CENTER_VERTICAL
        }
        val targetInfo = vertical()
        targetInfo.addView(text(
            if (mode == "all") "АКТИВНЫЙ РЕЖИМ  •  ОБЕ ИГРЫ"
            else "ВЫБРАНО  •  ${if (activeTarget == "java") "JAVA EDITION" else "BEDROCK EDITION"}",
            11f, Color.WHITE, true
        ))
        targetInfo.addView(text(
            if (activeTarget == "java") "JVM host, графика и Microsoft-вход готовятся."
            else "Официальная установленная версия Minecraft.",
            9f, muted
        ))
        targetPanel.addView(targetInfo, LinearLayout.LayoutParams(0, -2, 1f))
        if (mode == "all") {
            targetPanel.addView(action(if (activeTarget == "java") "JAVA  →" else "BEDROCK  →") {
                activeTarget = if (activeTarget == "java") "bedrock" else "java"
                prefs.edit().putString("active_target", activeTarget).apply()
                render()
            }, LinearLayout.LayoutParams(dp(112), dp(40)))
        }
        mainColumn.addView(targetPanel, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })

        val javaPrefs = getSharedPreferences("nexora_java", MODE_PRIVATE)
        val selectedRuntimeName = javaPrefs.getString("selected_runtime", "").orEmpty()
        val selectedRuntimeDirectory = if (selectedRuntimeName.matches(Regex("[A-Za-z0-9._-]{1,80}"))) {
            File(filesDir, "java_runtimes/$selectedRuntimeName")
        } else {
            File(filesDir, "java_runtimes/__no_selected_runtime__")
        }
        val javaReport = runCatching {
            AndroidRuntimeInspector.inspect(selectedRuntimeDirectory)
        }.getOrNull()
        val bridgeMissing = FclRuntimeInspector.requiredBridgeLibraries.filter {
            !File(applicationInfo.nativeLibraryDir, it).isFile
        }
        val lwjglDirectory = File(filesDir, "app_runtime/lwjgl/3.3.3/natives/arm64")
        val lwjglCount = lwjglDirectory.listFiles()?.count {
            it.isFile && it.extension.equals("so", ignoreCase = true)
        } ?: 0
        val readiness = vertical().apply {
            background = shape(Color.rgb(18, 24, 20), border, 13)
            setPadding(dp(13), dp(10), dp(13), dp(10))
        }
        readiness.addView(text("JAVA • ГОТОВНОСТЬ К ЗАПУСКУ", 11f, green, true))
        readiness.addView(text(
            "Runtime: ${if (javaReport?.isReady == true) "ПРОВЕРЕН" else "НЕ ГОТОВ"}  •  FCL: ${if (bridgeMissing.isEmpty()) "найден" else "не подключён"}  •  LWJGL natives: $lwjglCount",
            10f, pale, true
        ))
        readiness.addView(text(
            if (javaReport?.isReady == true && bridgeMissing.isEmpty() && lwjglCount > 0) {
                "Предварительные компоненты обнаружены. Полный запуск Minecraft ещё требует интеграции игрового движка."
            } else {
                "Java Runtime: ${javaReport?.errors?.firstOrNull() ?: "не выбран"}. Не хватает FCL: ${bridgeMissing.joinToString().ifBlank { "нет" }}."
            },
            9f, muted
        ))
        readiness.addView(action("ПОДРОБНАЯ ПРОВЕРКА JAVA", false) {
            tab = "JAVA ВЕРСИИ"
            render()
            inspectFclBridgeReadiness()
        }, LinearLayout.LayoutParams(-1, dp(36)).apply { topMargin = dp(6) })
        sideColumn.addView(readiness, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })

        val playRow = horizontal().apply { gravity = Gravity.CENTER }
        playRow.addView(action(
            if (activeTarget == "java") "▶  ПОДГОТОВИТЬ JAVA" else "▶  ИГРАТЬ В BEDROCK",
            true
        ) {
            if (activeTarget == "bedrock") {
                if (!installedBedrock) {
                    toast("Сначала установи официальную Minecraft Bedrock через Google Play.")
                    openMinecraftStore()
                } else launchGame()
            } else {
                toast("Java Edition ещё готовится: необходимы JVM host, совместимая графика LWJGL и Microsoft-авторизация.")
                tab = "JAVA ВЕРСИИ"
                render()
            }
        }, LinearLayout.LayoutParams(0, dp(49), 1f).apply { rightMargin = dp(5) })
        playRow.addView(action("ВЕРСИИ  ↗") {
            tab = if (activeTarget == "java") "JAVA ВЕРСИИ" else "ВЕРСИИ"
            render()
        }, LinearLayout.LayoutParams(dp(112), dp(49)))
        mainColumn.addView(playRow, LinearLayout.LayoutParams(-1, dp(49)).apply { bottomMargin = dp(9) })

        val profile = vertical().apply {
            background = shape(Color.rgb(19, 22, 25), border, 13)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        profile.addView(text("АКТИВНЫЙ ПРОФИЛЬ", 10f, muted, true))
        profile.addView(text("◈  JAVA EDITION", 18f, Color.WHITE, true).apply {
            setPadding(0, dp(6), 0, dp(2))
        })
        profile.addView(text("ANDROID  •  ARM64  •  ${if (activeTarget == "java") "В РАЗРАБОТКЕ" else "ГОТОВО К ВЫБОРУ"}", 9f,
            if (activeTarget == "java") Color.rgb(255, 194, 104) else green, true))
        sideColumn.addView(profile, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })

        val quick = vertical().apply {
            background = shape(Color.rgb(19, 22, 25), border, 13)
            setPadding(dp(12), dp(11), dp(12), dp(11))
        }
        quick.addView(text("БЫСТРЫЙ ДОСТУП", 10f, muted, true))
        val quickRow1 = horizontal()
        quickRow1.addView(action("ВЕРСИИ") { tab = if (activeTarget == "java") "JAVA ВЕРСИИ" else "ВЕРСИИ"; render() },
            LinearLayout.LayoutParams(0, dp(39), 1f).apply { rightMargin = dp(4); topMargin = dp(8) })
        quickRow1.addView(action("ДОПОЛНЕНИЯ") { tab = "ДОПОЛНЕНИЯ"; render() },
            LinearLayout.LayoutParams(0, dp(39), 1f).apply { leftMargin = dp(4); topMargin = dp(8) })
        quick.addView(quickRow1)
        val quickRow2 = horizontal()
        quickRow2.addView(action("БИБЛИОТЕКА") { tab = "СБОРКИ"; render() },
            LinearLayout.LayoutParams(0, dp(39), 1f).apply { rightMargin = dp(4); topMargin = dp(6) })
        quickRow2.addView(action("НАСТРОЙКИ") { tab = "НАСТРОЙКИ"; render() },
            LinearLayout.LayoutParams(0, dp(39), 1f).apply { leftMargin = dp(4); topMargin = dp(6) })
        quick.addView(quickRow2)
        sideColumn.addView(quick, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })

        val roadmap = vertical().apply {
            background = shape(Color.rgb(19, 22, 25), border, 13)
            setPadding(dp(13), dp(12), dp(13), dp(12))
        }
        roadmap.addView(text("JAVA FIRST", 10f, green, true))
        roadmap.addView(text("Следующий этап — настоящий запуск Minecraft Java с авторизацией Microsoft и Android-графикой.", 10f, pale).apply {
            setPadding(0, dp(5), 0, 0)
        })
        roadmap.addView(text("Bedrock и дополнительные возможности останутся доступны в своих разделах.", 9f, muted).apply {
            setPadding(0, dp(5), 0, 0)
        })
        sideColumn.addView(roadmap)

        if (wide) {
            page.addView(mainColumn, LinearLayout.LayoutParams(0, -2, 1.55f).apply { rightMargin = dp(10) })
            page.addView(sideColumn, LinearLayout.LayoutParams(0, -2, 0.85f))
        } else {
            mainColumn.addView(sideColumn, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            page.addView(mainColumn, LinearLayout.LayoutParams(-1, -2))
        }
        body.addView(page, LinearLayout.LayoutParams(-1, -2))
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
                            .setMessage(links[0].first + "\nФайл попадёт в библиотеку NEXORA.")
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
                .setMessage("${formatSize(file.length())}\n${file.absolutePath}")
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
                    zip.write(("NEXORA Java profile: $name\nCreated by NEXORA BEDROCK").toByteArray())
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
        addHeading("BEDROCK VERSION CENTER", "Менеджер Minecraft Bedrock • официальные каналы и запуск из NEXORA")
        val installed = version()
        val packageInfo = try { packageManager.getPackageInfo(game, 0) } catch (_: Exception) { null }
        val panel = vertical().apply {
            background = shape(Color.rgb(13, 31, 48), green, 14)
            setPadding(dp(13), dp(11), dp(13), dp(11))
        }
        panel.addView(text("ТЕКУЩАЯ УСТАНОВКА", 11f, muted, true))
        panel.addView(text(installed ?: "Minecraft Bedrock не обнаружен", 22f, green, true))
        panel.addView(text(
            if (packageInfo != null) "Пакет: $game • Minecraft установлен на устройстве"
            else "Игра пока не установлена. Выбери официальный канал ниже.",
            10f, pale
        ))
        if (packageInfo != null) {
            val buildCode = if (android.os.Build.VERSION.SDK_INT >= 28) packageInfo.longVersionCode else packageInfo.versionCode.toLong()
            val apkFile = File(packageInfo.applicationInfo?.sourceDir.orEmpty())
            val dateFormat = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault())
            val launchable = packageManager.getLaunchIntentForPackage(game) != null
            panel.addView(text("BUILD $buildCode  •  APK ${formatSize(apkFile.length())}", 10f, muted, true))
            panel.addView(text("УСТАНОВЛЕНА: ${dateFormat.format(java.util.Date(packageInfo.firstInstallTime))}", 10f, pale))
            panel.addView(text("ОБНОВЛЕНА: ${dateFormat.format(java.util.Date(packageInfo.lastUpdateTime))}", 10f, pale))
            panel.addView(text(
                if (launchable) "СОСТОЯНИЕ: ГОТОВА К ЗАПУСКУ ИЗ NEXORA" else "СОСТОЯНИЕ: НЕ НАЙДЕНА ТОЧКА ЗАПУСКА",
                10f, if (launchable) green else Color.rgb(255, 190, 100), true
            ))
            val launchPrefs = getSharedPreferences("bedrock_versions", MODE_PRIVATE)
            val lastLaunch = launchPrefs.getLong("last_launch", 0L)
            val launchCount = launchPrefs.getInt("launch_count", 0)
            if (launchCount > 0) {
                val lastText = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault())
                    .format(java.util.Date(lastLaunch))
                panel.addView(text("ЗАПУСКОВ ИЗ NEXORA: $launchCount  •  ПОСЛЕДНИЙ: $lastText", 9f, muted))
            }
        }
        card(panel)

        if (packageInfo != null) {
            body.addView(action("⚙  УПРАВЛЯТЬ УСТАНОВКОЙ BEDROCK", false) {
                try {
                    startActivity(Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:$game")
                    ))
                } catch (_: Exception) { toast("Не удалось открыть настройки приложения") }
            }, LinearLayout.LayoutParams(-1, dp(40)).apply { topMargin = dp(6) })
        }
        body.addView(action("↻  ОБНОВИТЬ СВЕДЕНИЯ ОБ УСТАНОВКЕ", false) {
            render()
        }, LinearLayout.LayoutParams(-1, dp(40)).apply { topMargin = dp(5) })

        val prefs = getSharedPreferences("bedrock_versions", MODE_PRIVATE)
        val selected = prefs.getString("channel", "stable") ?: "stable"
        body.addView(text("КАНАЛ ВЕРСИЙ", 14f, Color.WHITE, true))
        body.addView(text("Google Play управляет подписанными пакетами и лицензией Minecraft. Stable — обычный релиз; Beta — тестовая сборка, которая заменяет обычный клиент. Выбор канала здесь не меняет игру сам по себе: переход подтверждается в Google Play.", 11f, muted))
        if (selected == "beta") {
            val warning = vertical().apply {
                background = shape(Color.rgb(54, 39, 20), Color.rgb(235, 169, 70), 11)
                setPadding(dp(10), dp(8), dp(10), dp(8))
            }
            warning.addView(text("⚠  ПЕРЕД УСТАНОВКОЙ BETA", 12f, Color.rgb(255, 205, 120), true))
            warning.addView(text("Сделай резервную копию миров. Бета заменяет обычный Minecraft, может содержать ошибки, а миры из новой версии могут не открыться в старой.", 10f, pale))
            body.addView(warning, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
            body.addView(action("ОФИЦИАЛЬНАЯ ИНСТРУКЦИЯ MINECRAFT BETA", false) {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://help.minecraft.net/hc/en-us/articles/4423653831821")))
                } catch (_: Exception) { toast("Не удалось открыть инструкцию") }
            }, LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(5) })
        }
        val channels = horizontal().apply { gravity = Gravity.CENTER }
        channels.addView(action(if (selected == "stable") "✓ STABLE" else "STABLE", selected == "stable") {
            prefs.edit().putString("channel", "stable").apply()
            render()
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(5) })
        channels.addView(action(if (selected == "beta") "✓ BETA" else "BETA", selected == "beta") {
            prefs.edit().putString("channel", "beta").apply()
            render()
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(5) })
        body.addView(channels)

        body.addView(action(if (selected == "beta") "ОТКРЫТЬ ОФИЦИАЛЬНОЕ БЕТА-ТЕСТИРОВАНИЕ" else "СКАЧАТЬ / ОБНОВИТЬ BEDROCK", true) {
            val target = if (selected == "beta")
                "https://play.google.com/apps/testing/$game"
            else
                "https://play.google.com/store/apps/details?id=$game"
            val openStore = {
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
                catch (_: Exception) { toast("Не удалось открыть Google Play") }
            }
            if (selected == "beta") {
                android.app.AlertDialog.Builder(this)
                    .setTitle("Перейти на Minecraft Beta?")
                    .setMessage("Бета заменит обычный Minecraft. Сначала сделай резервные копии важных миров. Продолжить в Google Play?")
                    .setNegativeButton("ОТМЕНА", null)
                    .setPositiveButton("ПРОДОЛЖИТЬ") { _, _ -> openStore() }
                    .show()
            } else {
                openStore()
            }
        }, LinearLayout.LayoutParams(-1, dp(45)).apply { topMargin = dp(8) })

        body.addView(action("▶  ЗАПУСТИТЬ BEDROCK ИЗ NEXORA", true) {
            launchGame()
        }, LinearLayout.LayoutParams(-1, dp(45)).apply { topMargin = dp(7) })

        val note = vertical().apply {
            background = shape(surface2, border, 12)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        note.addView(text("ВАЖНО О СТАРЫХ ВЕРСИЯХ", 12f, green, true))
        note.addView(text("Публичного официального каталога APK всех исторических Android-версий Minecraft нет. Google Play выдаёт совместимую подписанную версию для аккаунта и устройства, поэтому NEXORA не может честно обещать установку любой старой версии одним нажатием. Отдельный процесс Minecraft также запускается Android как самостоятельное приложение — лаунчер может управлять запуском, но не встраивать игру в своё окно.", 11f, pale))
        body.addView(note, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }



    private var officialJavaVersionRows: List<JSONObject> = emptyList()

    private fun javaVersionsPage() {
        addHeading("JAVA VERSION MANAGER", "Официальный каталог Mojang • загрузка клиентских файлов по версиям")
        val intro = vertical()
        intro.addView(text("УСТАНОВКА JAVA-ВЕРСИЙ", 15f, green, true))
        intro.addView(text("Каталог содержит официальные release и snapshot версии Mojang, включая старые версии. Поиск работает по всему загруженному манифесту. NEXORA скачивает клиент, библиотеки и игровые ресурсы; Android Runtime и графический движок ещё предстоит подключить для запуска.", 11f, pale))
        card(intro)
        val status = text("Нажми «ОБНОВИТЬ СПИСОК», чтобы загрузить полный официальный каталог.", 11f, muted)
        body.addView(status)
        val filter = EditText(this).apply {
            hint = "Найти версию: 1.8.9, 1.12.2, 1.20.4..."
            setSingleLine(true); setTextSize(12f); setTextColor(pale); setHintTextColor(muted)
            background = getDrawable(R.drawable.nexora_glass)
            setPadding(dp(12), dp(4), dp(12), dp(4))
        }
        body.addView(filter, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(5); bottomMargin = dp(6) })
        val results = vertical()
        body.addView(results)
        filter.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (officialJavaVersionRows.isNotEmpty()) renderOfficialJavaVersions(s?.toString().orEmpty(), status, results)
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        body.addView(action("↻  ОБНОВИТЬ ПОЛНЫЙ СПИСОК ВЕРСИЙ", true) {
            loadOfficialJavaVersions(status, results)
        }, LinearLayout.LayoutParams(-1, dp(43)))
        body.addView(action("＋  ИМПОРТИРОВАТЬ ANDROID JAVA RUNTIME (.ZIP / .TAR.XZ)", true) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }, 104)
        }, LinearLayout.LayoutParams(-1, dp(42)))
        body.addView(text("Поддерживаются ZIP и TAR.XZ с Android ARM64 (aarch64) Runtime. Обычный Windows/Linux JRE не подойдёт. Импортируй архив только из доверенного источника: NEXORA проверит архитектуру libjvm.so и наличие bin/java.", 10f, muted))
        body.addView(text("JAVA RUNTIME ВНУТРИ NEXORA", 11f, green, true))
        body.addView(text("В эту сборку включены проверенные Android ARM64 OpenJDK 17, 21 и 25. Установи нужную версию в память приложения одним нажатием.", 10f, muted))
        listOf(17, 21, 25).forEach { major ->
            val exists = compatibleJavaRuntime(major) != null
            body.addView(action(
                if (exists) "✓  JAVA $major УСТАНОВЛЕНА • ПЕРЕУСТАНОВИТЬ" else "⬇  УСТАНОВИТЬ JAVA $major ИЗ NEXORA",
                exists
            ) {
                installBundledJavaRuntime(major)
            }, LinearLayout.LayoutParams(-1, dp(37)).apply { bottomMargin = dp(3) })
        }
        body.addView(text("СКАЧАТЬ ПРОВЕРЕННЫЙ ANDROID ARM64 RUNTIME", 11f, green, true))
        body.addView(text("Проверенные сборки Android OpenJDK от AngelAuraMC. NEXORA проверит SHA-256 архива перед распаковкой. Размер загрузки — примерно 26–38 МБ.", 10f, muted))
        listOf(8, 17, 21, 25).forEach { major ->
            body.addView(action("⬇  СКАЧАТЬ JAVA $major • ARM64", false) {
                downloadOfficialJavaRuntime(major)
            }, LinearLayout.LayoutParams(-1, dp(36)).apply { bottomMargin = dp(3) })
        }
        body.addView(action("ИСТОЧНИК И ЛИЦЕНЗИИ OPENJDK", false) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/AngelAuraMC/angelauramc-openjdk-build")))
        }, LinearLayout.LayoutParams(-1, dp(34)))
        val runtimeRoot = File(filesDir, "java_runtimes").apply { mkdirs() }
        val runtimes = runtimeRoot.listFiles()?.filter { it.isDirectory && File(it, "runtime.properties").isFile }.orEmpty()
        body.addView(text("ПОДБОР JAVA ДЛЯ MINECRAFT", 11f, green, true))
        body.addView(text("26.1+ — Java 25 • 1.20.5–1.21.x — Java 21 • 1.18–1.20.4 — Java 17 • 1.17 — Java 16 • 1.12–1.16.5 — Java 8. Для модпаков проверяй требования загрузчика.", 10f, muted))
        val runtimePrefs = getSharedPreferences("nexora_java", MODE_PRIVATE)
        val selectedRuntime = runtimePrefs.getString("selected_runtime", "")
        val selectedRuntimeFile = runtimes.firstOrNull { it.name == selectedRuntime }
        body.addView(text("ВЫБРАННЫЙ RUNTIME: ${selectedRuntimeFile?.name ?: "не выбран"}", 11f, if (selectedRuntimeFile != null) green else muted, true))
        body.addView(text("Выбор сохраняется и станет основным Java Runtime после подключения игрового движка. Совместимость проверяй по требованиям конкретной версии Minecraft.", 10f, muted))
        val glesVersion = try {
            (getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager)
                .deviceConfigurationInfo.reqGlEsVersion
        } catch (_: Exception) { 0 }
        val glesMajor = glesVersion shr 16
        val glesMinor = glesVersion and 0xffff
        val glesText = if (glesVersion == 0) "не определено" else "$glesMajor.$glesMinor"
        val arm64 = android.os.Build.SUPPORTED_ABIS.contains("arm64-v8a")
        val vulkan = packageManager.hasSystemFeature("android.hardware.vulkan.level")
        val graphicsPanel = vertical().apply {
            background = shape(Color.rgb(13, 31, 48), green, 12)
            setPadding(dp(11), dp(9), dp(11), dp(9))
        }
        graphicsPanel.addView(text("ПРОВЕРКА ГРАФИЧЕСКОЙ СОВМЕСТИМОСТИ", 11f, green, true))
        graphicsPanel.addView(text(
            "ABI: ${android.os.Build.SUPPORTED_ABIS.joinToString()}  •  OpenGL ES: $glesText  •  Vulkan: ${if (vulkan) "обнаружен" else "не обнаружен"}",
            10f, pale
        ))
        graphicsPanel.addView(text(
            if (!arm64) "Для текущих Runtime нужен ARM64 (arm64-v8a)."
            else if (glesVersion >= 0x30000) "Устройство подходит по базовым требованиям MobileGlues (GLES 3.0+); предпочтительно GLES 3.2."
            else "OpenGL ES ниже 3.0: современный MobileGlues backend может не запуститься.",
            10f, if (arm64 && glesVersion >= 0x30000) green else Color.rgb(255, 190, 90)
        ))
        graphicsPanel.addView(text(
            "MobileGlues ARM64 уже собран из исходников и включён в APK. Native-модуль проверяется отдельно; следующий этап — подготовка Android Surface и моста GLFW/LWJGL. Игровой рендерер пока не подключён.",
            10f, muted
        ))
        body.addView(graphicsPanel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7); bottomMargin = dp(7) })
        body.addView(action("▶  ЗАПУСТИТЬ ТЕСТ OPENGL", true) {
            startActivity(Intent(this, GraphicsTestActivity::class.java))
        }, LinearLayout.LayoutParams(-1, dp(43)).apply { bottomMargin = dp(7) })
        body.addView(action("⚙  ПРОВЕРИТЬ MOBILEGLUES NATIVE", false) {
            startActivity(Intent(this, MobileGluesProbeActivity::class.java))
        }, LinearLayout.LayoutParams(-1, dp(43)).apply { bottomMargin = dp(7) })
        body.addView(action("▣  ПРОВЕРИТЬ ANDROID GAME SURFACE", false) {
            startActivity(Intent(this, AndroidGameSurfaceTestActivity::class.java))
        }, LinearLayout.LayoutParams(-1, dp(43)).apply { bottomMargin = dp(7) })

        body.addView(action("⚙  ПРОВЕРИТЬ FCL + LWJGL", false) {
            inspectFclBridgeReadiness()
        }, LinearLayout.LayoutParams(-1, dp(43)).apply { bottomMargin = dp(7) })

        body.addView(text("УСТАНОВЛЕННЫЕ RUNTIMES: ${runtimes.size}", 11f, green, true))
        runtimes.forEach { runtime ->
            val properties = File(runtime, "runtime.properties").readLines()
            val info = properties.filter {
                it.startsWith("architecture=") || it.startsWith("javaVersion=") || it.startsWith("libjvm=")
            }.joinToString(" • ")
            val javaRelative = properties.firstOrNull { it.startsWith("java=") }?.substringAfter("=")
            val runtimeVersion = properties.firstOrNull { it.startsWith("javaVersion=") }?.substringAfter("=") ?: "unknown"
            val isSelected = runtime.name == selectedRuntime
            body.addView(text("${if (isSelected) "✓ " else "• "}${runtime.name}  —  ${info}", 10f, if (isSelected) green else pale, isSelected))
            body.addView(action(if (isSelected) "✓  ОСНОВНОЙ RUNTIME" else "ВЫБРАТЬ JAVA ${runtimeVersion}", isSelected) {
                runtimePrefs.edit().putString("selected_runtime", runtime.name).apply()
                toast("Основной Java Runtime: ${runtime.name}")
                render()
            }, LinearLayout.LayoutParams(-1, dp(36)))
            if (!javaRelative.isNullOrBlank() && javaRelative != "not-found") {
                body.addView(action("▶  ПРОВЕРИТЬ JAVA RUNTIME • ${runtime.name}", false) {
                    testJavaRuntime(runtime, javaRelative)
                }, LinearLayout.LayoutParams(-1, dp(36)))
            }
            body.addView(action("⚗  ПРОВЕРИТЬ СОЗДАНИЕ JVM • ${runtime.name}", false) {
                val report = AndroidRuntimeInspector.inspect(runtime)
                if (!report.isReady) {
                    toast("Runtime не прошёл ARM64-проверку: ${report.errors.firstOrNull() ?: "неизвестная ошибка"}")
                } else {
                    startActivity(Intent(this, JvmProbeActivity::class.java).apply {
                        putExtra("runtime", report.root!!.absolutePath)
                        putExtra("java", report.javaExecutable!!.relativeTo(report.root!!).invariantSeparatorsPath)
                        putExtra("jli", report.jliLibrary!!.absolutePath)
                        putExtra("jvm", report.jvmLibrary!!.absolutePath)
                    })
                }
            }, LinearLayout.LayoutParams(-1, dp(36)))
            body.addView(action("УДАЛИТЬ RUNTIME • ${runtime.name}", false) {
                android.app.AlertDialog.Builder(this)
                    .setTitle("Удалить Java Runtime?")
                    .setMessage("Файлы ${runtime.name} будут удалены из NEXORA.")
                    .setNegativeButton("ОТМЕНА", null)
                    .setPositiveButton("УДАЛИТЬ") { _, _ ->
                        if (runtime.deleteRecursively()) {
                            if (runtimePrefs.getString("selected_runtime", "") == runtime.name)
                                runtimePrefs.edit().remove("selected_runtime").apply()
                            toast("Runtime удалён")
                            render()
                        } else toast("Не удалось удалить Runtime")
                    }.show()
            }, LinearLayout.LayoutParams(-1, dp(34)))
        }
        body.addView(action("ОТКРЫТЬ ПАПКУ JAVA-ФАЙЛОВ") {
            val dir = File(filesDir, "java_versions").apply { mkdirs() }
            toast("Java-файлы хранятся во внутренней папке приложения: ${dir.name}")
        }, LinearLayout.LayoutParams(-1, dp(40)))
    }

    private fun inspectFclBridgeReadiness() {
        val runtimeName = getSharedPreferences("nexora_java", MODE_PRIVATE)
            .getString("selected_runtime", "")
            .orEmpty()
        val runtime = if (runtimeName.matches(Regex("[A-Za-z0-9._-]{1,80}"))) {
            File(filesDir, "java_runtimes/$runtimeName")
        } else {
            File(filesDir, "java_runtimes/__no_selected_runtime__")
        }
        try {
            val bridge = AndroidNativeWindowBridge()
            val report = FclRuntimeInspector.inspect(
                File(applicationInfo.nativeLibraryDir),
                File(filesDir, "app_runtime/lwjgl/3.3.3/natives/arm64"),
                runtime,
                bridge::nativeProbeSharedLibrary
            )
            val message = buildString {
                appendLine("FCL NATIVE BRIDGE")
                report.bridgeLibraries.forEach { library ->
                    appendLine("${if (library.loaded) "✓" else "✕"} ${library.name}")
                    if (!library.loaded) appendLine("  ${library.message}")
                }
                appendLine()
                appendLine("LWJGL natives: ${report.lwjglNativeLibraries.size}")
                appendLine("Java Runtime: ${if (report.javaRuntimeReady) "READY" else "NOT READY"}")
                report.javaRuntime?.errors?.forEach { appendLine("• $it") }
                appendLine()
                append(if (report.readyForBridgeIntegration) {
                    "Предварительные зависимости найдены. Это ещё не означает, что Minecraft запускается."
                } else {
                    "FCL ещё не подключён полностью. Проверка не запускает игру и не изменяет файлы."
                })
            }
            android.app.AlertDialog.Builder(this)
                .setTitle("Проверка FCL / LWJGL")
                .setMessage(message)
                .setPositiveButton("ОК", null)
                .show()
        } catch (error: Throwable) {
            toast("Проверка native-моста не удалась: ${error.message ?: error.javaClass.simpleName}")
        }
    }

    private fun requiredJavaMajor(versionId: String): Int? =
        MinecraftJavaRequirement.forVersion(versionId)

    private fun runtimeJavaMajor(runtime: File): Int? {
        val properties = File(runtime, "runtime.properties")
        if (!properties.isFile) return null
        val version = properties.readLines().firstOrNull { it.startsWith("javaVersion=") }
            ?.substringAfter("=")?.trim()?.removeSurrounding("\"") ?: return null
        val parts = version.split(".", "-", "_")
        return if (parts.firstOrNull() == "1") parts.getOrNull(1)?.toIntOrNull()
            else parts.firstOrNull()?.toIntOrNull()
    }

    private fun compatibleJavaRuntime(requiredMajor: Int): File? {
        val root = File(filesDir, "java_runtimes")
        return root.listFiles()?.asSequence()
            ?.filter { runtime ->
                val properties = File(runtime, "runtime.properties")
                if (!runtime.isDirectory || !properties.isFile) return@filter false
                val javaRelative = properties.readLines().firstOrNull { it.startsWith("java=") }
                    ?.substringAfter("=")?.trim().orEmpty()
                if (javaRelative.isBlank()) return@filter false
                val executable = try { File(runtime, javaRelative).canonicalFile } catch (_: Exception) { return@filter false }
                executable.path.startsWith(runtime.canonicalPath + File.separator) && executable.isFile
            }
            ?.filter { runtimeJavaMajor(it) == requiredMajor }
            ?.sortedBy { it.name }
            ?.firstOrNull()
    }

    private fun renderOfficialJavaVersions(query: String, status: TextView, results: LinearLayout) {
        results.removeAllViews()
        val q = query.trim()
        val matches = if (q.isBlank()) officialJavaVersionRows.take(60)
            else officialJavaVersionRows.filter { it.optString("id").contains(q, true) }.take(100)
        status.text = if (q.isBlank())
            "Каталог: ${officialJavaVersionRows.size} релизов и снапшотов • последние ${matches.size} показаны."
        else "Найдено: ${matches.size} • поиск по полному каталогу (показано максимум 100)."
        if (matches.isEmpty()) {
            results.addView(text("Ничего не найдено. Проверь номер версии.", 11f, muted))
            return
        }
        matches.forEach { item ->
            val id = item.optString("id")
            val type = item.optString("type")
            val row = vertical().apply {
                background = getDrawable(R.drawable.nexora_glass)
                setPadding(dp(10), dp(7), dp(10), dp(7))
            }
            val jar = File(filesDir, "java_versions/$id/client.jar")
            val installed = File(filesDir, "java_versions/$id/install.complete").isFile && jar.isFile
            row.addView(text(id, 14f, Color.WHITE, true))
            row.addView(text("${type.uppercase()} • ${item.optString("releaseTime", "").take(10)}", 9f, muted))
            val requiredJava = requiredJavaMajor(id)
            if (requiredJava != null) {
                val runtimePrefs = getSharedPreferences("nexora_java", MODE_PRIVATE)
                val selectedRuntimeName = runtimePrefs.getString("selected_runtime", "").orEmpty()
                val selectedRuntime = File(filesDir, "java_runtimes/$selectedRuntimeName")
                val runtimeProps = File(selectedRuntime, "runtime.properties")
                val installedJava = if (runtimeProps.isFile) runtimeJavaMajor(selectedRuntime) else null
                val compatibility = when {
                    installedJava == null -> "Нужна Java $requiredJava • Runtime не выбран"
                    installedJava == requiredJava -> "✓ Java $installedJava подходит"
                    else -> "⚠ Нужна Java $requiredJava • выбрана Java $installedJava"
                }
                row.addView(text(compatibility, 9f, when {
                    installedJava == requiredJava -> green
                    installedJava == null -> muted
                    else -> Color.rgb(255, 190, 90)
                }, installedJava == requiredJava))
                val matchingRuntime = compatibleJavaRuntime(requiredJava)
                if (matchingRuntime != null) {
                    row.addView(action("✓  ВЫБРАТЬ JAVA $requiredJava • ${matchingRuntime.name}", false) {
                        runtimePrefs.edit().putString("selected_runtime", matchingRuntime.name).apply()
                        toast("Для Minecraft $id выбран совместимый Java $requiredJava: ${matchingRuntime.name}")
                    })
                } else {
                    row.addView(text("Совместимый Android Runtime Java $requiredJava пока не импортирован.", 9f, muted))
                    if (requiredJava in listOf(8, 17, 21, 25)) {
                        row.addView(action("⬇  ПОЛУЧИТЬ JAVA $requiredJava", false) {
                            if (requiredJava == 8) downloadOfficialJavaRuntime(requiredJava)
                            else installBundledJavaRuntime(requiredJava)
                        })
                    } else {
                        row.addView(text("Для Java $requiredJava используй импорт Android Runtime из менеджера.", 9f, muted))
                    }
                }
            }
            row.addView(text(
                if (installed) "✓ КЛИЕНТ НА ДИСКЕ • ${formatSize(jar.length())}"
                else "НЕ УСТАНОВЛЕНА",
                9f, if (installed) green else muted, installed
            ))
            row.addView(action(if (installed) "ПЕРЕУСТАНОВИТЬ $id" else "УСТАНОВИТЬ $id", true) {
                installOfficialJavaClient(id, item.optString("url"))
            })
            if (installed) {
                row.addView(action("ПРОВЕРИТЬ ПЛАН ЗАПУСКА", false) {
                    inspectJavaLaunchPlan(id)
                })
            }
            results.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(5) })
        }
    }

    private fun inspectJavaLaunchPlan(versionId: String) {
        try {
            val prefs = getSharedPreferences("nexora_java", MODE_PRIVATE)
            val requiredMajor = requiredJavaMajor(versionId)
            val runtimeRoot = File(filesDir, "java_runtimes").canonicalFile
            val storedName = prefs.getString("selected_runtime", "").orEmpty()
            val storedRuntime = if (storedName.matches(Regex("[A-Za-z0-9._-]{1,80}"))) {
                try { File(runtimeRoot, storedName).canonicalFile } catch (_: Exception) { null }
            } else null
            val storedIsValid = storedRuntime != null &&
                storedRuntime.path.startsWith(runtimeRoot.path + File.separator) &&
                storedRuntime.isDirectory && File(storedRuntime, "runtime.properties").isFile
            val runtimeDir = storedRuntime?.takeIf {
                storedIsValid && (requiredMajor == null || runtimeJavaMajor(it) == requiredMajor)
            } ?: requiredMajor?.let { compatibleJavaRuntime(it) }?.canonicalFile
                ?: error(
                    if (requiredMajor == null) "Сначала импортируй Android Java Runtime в менеджере Runtime"
                    else "Для Minecraft $versionId нужна Java $requiredMajor. Установи её в менеджере Runtime."
                )
            require(runtimeDir.path.startsWith(runtimeRoot.path + File.separator) && runtimeDir.isDirectory) {
                "Выбранный Runtime не найден"
            }
            prefs.edit().putString("selected_runtime", runtimeDir.name).apply()
            val runtimeProperties = File(runtimeDir, "runtime.properties")
            val javaRelative = runtimeProperties.readLines().firstOrNull { it.startsWith("java=") }
                ?.substringAfter("=")?.trim().orEmpty()
            require(javaRelative.isNotBlank()) { "В Runtime не указан путь к Java executable" }
            val javaExecutable = File(runtimeDir, javaRelative).canonicalFile
            require(javaExecutable.path.startsWith(runtimeDir.path + File.separator) && javaExecutable.isFile) {
                "В Runtime отсутствует указанный Java executable"
            }
            val actualMajor = runtimeJavaMajor(runtimeDir)
            if (requiredMajor != null) {
                require(actualMajor == requiredMajor) {
                    "Minecraft $versionId требует Java $requiredMajor, а выбранный Runtime: ${actualMajor?.let { "Java $it" } ?: "неизвестная версия"}. Выбери совместимый Runtime в каталоге версий."
                }
            }
            val versionDir = File(filesDir, "java_versions/$versionId").canonicalFile
            val versionsRoot = File(filesDir, "java_versions").canonicalFile
            require(versionDir.path.startsWith(versionsRoot.path + File.separator)) { "Некорректная папка версии" }
            // The launcher supplies explicit width/height substitutions, so enable
            // Mojang's corresponding conditional arguments in the resolved plan.
            val displayMetrics = resources.displayMetrics
            val resolutionWidth = displayMetrics.widthPixels.coerceIn(1, 16384)
            val resolutionHeight = displayMetrics.heightPixels.coerceIn(1, 16384)
            val plan = JavaLaunchPlan.create(
                versionDir,
                File(filesDir, "java_games/$versionId").apply { mkdirs() },
                runtimeDir,
                features = mapOf("has_custom_resolution" to true),
                resolutionWidth = resolutionWidth,
                resolutionHeight = resolutionHeight
            )
            val message = buildString {
                appendLine("Версия: ${plan.versionId}")
                appendLine("Главный класс: ${plan.mainClass}")
                appendLine("JAR в classpath: ${plan.classpath.size}")
                appendLine("JVM-аргументов: ${plan.jvmArguments.size}")
                appendLine("Игровых аргументов: ${plan.gameArguments.size}")
                appendLine("Runtime: ${runtimeDir.name}")
                appendLine("JLI: ${plan.jliLibrary.relativeTo(runtimeDir).invariantSeparatorsPath}")
                appendLine("JVM: ${plan.jvmLibrary.relativeTo(runtimeDir).invariantSeparatorsPath}")
                appendLine()
                append("План сформирован. JLI и JVM-библиотеки найдены и проверены по расположению; нативный JVM host, Android-графический backend и авторизация пока не подключены.")
            }
            android.app.AlertDialog.Builder(this)
                .setTitle("План запуска • $versionId")
                .setMessage(message)
                .setPositiveButton("ОК", null)
                .show()
        } catch (e: Exception) {
            android.app.AlertDialog.Builder(this)
                .setTitle("Не удалось подготовить запуск")
                .setMessage(e.message ?: "Неизвестная ошибка")
                .setPositiveButton("ОК", null)
                .show()
        }
    }

    private fun loadOfficialJavaVersions(status: TextView, results: LinearLayout) {
        status.text = "Получаем полный официальный список версий…"
        results.removeAllViews()
        Thread {
            try {
                val url = URL("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 25000
                    setRequestProperty("User-Agent", "NEXORA-Launcher/1.0 (Android)")
                }
                val manifestText = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val manifest = JSONObject(manifestText)
                val versions = manifest.getJSONArray("versions")
                val versionRows = ArrayList<JSONObject>()
                for (i in 0 until versions.length()) {
                    val item = versions.getJSONObject(i)
                    val type = item.optString("type")
                    if (type == "release" || type == "snapshot") versionRows.add(item)
                }
                runOnUiThread {
                    if (tab != "JAVA ВЕРСИИ") return@runOnUiThread
                    officialJavaVersionRows = versionRows
                    renderOfficialJavaVersions("", status, results)
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Не удалось загрузить каталог: ${e.message ?: "ошибка сети"}" }
            }
        }.start()
    }

    private fun installOfficialJavaClient(versionId: String, metadataUrl: String) {
        if (busy) { toast("Дождись завершения текущей загрузки"); return }
        busy = true
        toast("Подготавливаем полную установку Minecraft Java $versionId…")
        Thread {
            try {
                require(versionId.matches(Regex("[A-Za-z0-9._-]{1,80}"))) { "Некорректный ID версии" }
                require(metadataUrl.startsWith("https://piston-meta.mojang.com/") ||
                    metadataUrl.startsWith("https://launchermeta.mojang.com/")) { "Неизвестный источник метаданных" }
                val connection = (URL(metadataUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 30000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "NEXORA-Launcher/1.0 (Android)")
                }
                val metadataText = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()

                val root = File(filesDir, "java_versions").apply { mkdirs() }
                val result = JavaVersionInstaller.install(versionId, metadataText, root)
                runOnUiThread {
                    busy = false
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Java $versionId подготовлена")
                        .setMessage(
                            "Клиент: ${formatSize(result.clientBytes)}\n" +
                            "Библиотеки: ${result.libraryCount}\n" +
                            "Ресурсы: ${result.assetCount}\n" +
                            "Всего загружено: ${formatSize(result.totalBytes)}\n\n" +
                            "Файлы проверены по SHA-1. Нативный Android-графический движок и Java Runtime ещё нужно подключить перед запуском."
                        )
                        .setPositiveButton("ОК", null).show()
                    toast("Minecraft Java $versionId: компоненты загружены")
                }
            } catch (e: Exception) {
                runOnUiThread {
                    busy = false
                    toast("Ошибка установки $versionId: ${e.message ?: "ошибка"}")
                }
            }
        }.start()
    }

    private var javaProjectType = "mod"
    private var javaLoader = ""
    private var javaGameVersion = ""

    private fun javaCatalog() {
        addHeading("JAVA EDITION", "Моды, шейдеры, ресурспаки и модпаки для Minecraft Java.")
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
        body.addView(action("ПРОВЕРИТЬ ANDROID SURFACE + EGL") {
            startActivity(Intent(this, AndroidGameSurfaceHostTestActivity::class.java))
        }, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(6) })
        body.addView(text("Профили Forge/Fabric/NeoForge здесь используются как фильтры совместимости каталога. Android ARM64 Java Runtime уже встроен в NEXORA и доступен в менеджере версий. Полноценный запуск Minecraft Java пока готовится: ещё подключаются JVM host, Android-графика LWJGL/GLFW и авторизация.", 10f, muted))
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
        addHeading("НАСТРОЙКИ", "NEXORA BEDROCK • 0.9.7")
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
    private fun importJavaRuntime(uri: Uri) {
        if (busy) { toast("Дождись завершения текущей операции"); return }
        busy = true
        Thread {
            var destination: File? = null
            try {
                val displayName = if (uri.scheme == "file") {
                    uri.lastPathSegment?.substringAfterLast('/') ?: "android-runtime.tar.xz"
                } else {
                    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    } ?: "android-runtime.zip"
                }
                val safeName = displayName.substringBeforeLast('.', displayName)
                    .replace(Regex("[^A-Za-z0-9._-]"), "_").take(50).ifBlank { "runtime" }
                val root = File(filesDir, "java_runtimes").apply { mkdirs() }
                val runtimeDir = File(root, safeName + "_" + System.currentTimeMillis())
                destination = runtimeDir
                require(runtimeDir.mkdirs()) { "Не удалось создать папку runtime" }
                val archiveName = displayName.lowercase()
                val isTarXz = archiveName.endsWith(".tar.xz")
                require(isTarXz || archiveName.endsWith(".zip")) {
                    "Выбери архив Android Runtime в формате .zip или .tar.xz"
                }
                var total = 0L
                var entries = 0
                fun safeRuntimeEntryTarget(entryName: String, isDirectory: Boolean): File? {
                    entries++
                    require(entries <= 20000) { "В архиве слишком много файлов" }
                    var normalized = entryName.replace('\\', '/').trimEnd('/')
                    while (normalized.startsWith("./")) normalized = normalized.substring(2)
                    if (normalized == "." && isDirectory) return null
                    require(normalized.isNotBlank() && !normalized.startsWith('/') &&
                        normalized.split('/').none { it == ".." || it == "." || it.isBlank() }) {
                        "Небезопасный путь в архиве"
                    }
                    val out = File(runtimeDir, normalized).canonicalFile
                    require(out.path.startsWith(runtimeDir.canonicalPath + File.separator)) {
                        "Путь выходит за пределы runtime"
                    }
                    return out
                }
                fun extractEntry(entryName: String, isDirectory: Boolean, input: java.io.InputStream) {
                    val out = safeRuntimeEntryTarget(entryName, isDirectory) ?: return
                    if (isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { output ->
                            val buffer = ByteArray(65536)
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                total += n
                                require(total <= 1024L * 1024 * 1024) { "Runtime архив превышает 1 ГБ распакованных данных" }
                                output.write(buffer, 0, n)
                            }
                        }
                    }
                }
                val archiveInput = if (uri.scheme == "file") {
                    File(requireNotNull(uri.path) { "Путь к архиву не указан" }).inputStream()
                } else {
                    contentResolver.openInputStream(uri)
                }
                archiveInput.use { raw ->
                    requireNotNull(raw) { "Не удалось открыть архив" }
                    if (isTarXz) {
                        org.apache.commons.compress.archivers.tar.TarArchiveInputStream(
                            org.tukaani.xz.XZInputStream(raw)
                        ).use { tar ->
                            while (true) {
                                val entry = tar.nextTarEntry ?: break
                                if (entry.isSymbolicLink || entry.isLink) {
                                    val out = safeRuntimeEntryTarget(entry.name, false) ?: continue
                                    val linkName = entry.linkName.replace('\\', '/')
                                    require(linkName.isNotBlank() && !linkName.startsWith('/') &&
                                        !Regex("^[A-Za-z]:").containsMatchIn(linkName)) {
                                        "Небезопасная ссылка в TAR.XZ"
                                    }
                                    val target = if (entry.isSymbolicLink)
                                        File(out.parentFile, linkName).canonicalFile
                                    else File(runtimeDir, linkName).canonicalFile
                                    require(target.path.startsWith(runtimeDir.canonicalPath + File.separator) &&
                                        target.path != out.path) { "Ссылка выходит за пределы runtime" }
                                    out.parentFile?.mkdirs()
                                    if (entry.isSymbolicLink) {
                                        java.nio.file.Files.createSymbolicLink(out.toPath(), java.nio.file.Paths.get(linkName))
                                    } else {
                                        require(target.isFile) { "Цель жёсткой ссылки ещё не существует" }
                                        java.nio.file.Files.createLink(out.toPath(), target.toPath())
                                    }
                                } else {
                                    require(!entry.isCharacterDevice && !entry.isBlockDevice && !entry.isFIFO &&
                                        (entry.isFile || entry.isDirectory)) {
                                        "TAR.XZ содержит неподдерживаемый тип файла"
                                    }
                                    extractEntry(entry.name, entry.isDirectory, tar)
                                }
                            }
                        }
                    } else {
                        java.util.zip.ZipInputStream(raw).use { zip ->
                            while (true) {
                                val entry = zip.nextEntry ?: break
                                extractEntry(entry.name, entry.isDirectory, zip)
                                zip.closeEntry()
                            }
                        }
                    }
                }
                val jvm = runtimeDir.walkTopDown().firstOrNull {
                    it.isFile && it.name == "libjvm.so" &&
                        (it.parentFile?.name == "server" || it.parentFile?.parentFile?.name == "aarch64")
                } ?: error("В архиве не найден libjvm.so Android Runtime")
                fun requireArm64Elf(library: File) {
                    val header = ByteArray(20)
                    library.inputStream().use { input ->
                        require(input.read(header) == header.size) { "Повреждена ${library.name}" }
                    }
                    require(header[0] == 0x7f.toByte() && header[1] == 'E'.code.toByte() &&
                        header[2] == 'L'.code.toByte() && header[3] == 'F'.code.toByte()) {
                        "${library.name} не является ELF-библиотекой"
                    }
                    val machine = (header[18].toInt() and 0xff) or ((header[19].toInt() and 0xff) shl 8)
                    require(header[4] == 2.toByte() && machine == 183) {
                        "Нужна 64-битная ARM64 библиотека: ${library.name}"
                    }
                }
                requireArm64Elf(jvm)
                // JLI is the native launcher interface used to enter the JVM in-process.
                val jli = runtimeDir.walkTopDown().firstOrNull {
                    it.isFile && it.name == "libjli.so"
                } ?: error("В Android Runtime не найдена libjli.so — запуск JVM через JNI невозможен")
                require(jli.canonicalPath.startsWith(runtimeDir.canonicalPath + File.separator)) {
                    "libjli.so находится вне каталога Runtime"
                }
                requireArm64Elf(jli)
                val javaBin = runtimeDir.walkTopDown().firstOrNull { it.isFile && it.name == "java" && it.parentFile?.name == "bin" }
                    ?: error("В архиве не найден исполняемый файл bin/java")
                require(javaBin.setExecutable(true, true) || javaBin.canExecute()) {
                    "Не удалось подготовить bin/java к запуску"
                }
                val javaVersion = runtimeDir.walkTopDown().firstOrNull { it.isFile && it.name == "release" }
                    ?.useLines { lines -> lines.firstOrNull { it.startsWith("JAVA_VERSION=") }?.substringAfter("=")?.trim('"') }
                    ?: "unknown"
                File(runtimeDir, "runtime.properties").writeText(
                    "architecture=aarch64\njavaVersion=$javaVersion\n" +
                    "libjvm=${jvm.relativeTo(runtimeDir).invariantSeparatorsPath}\n" +
                    "libjli=${jli.relativeTo(runtimeDir).invariantSeparatorsPath}\n" +
                    "java=${javaBin.relativeTo(runtimeDir).invariantSeparatorsPath}\n"
                )
                runOnUiThread {
                    busy = false
                    toast("Android ARM64 Runtime импортирован и проверен: ${runtimeDir.name}")
                    render()
                }
            } catch (e: Exception) {
                destination?.deleteRecursively()
                runOnUiThread {
                    busy = false
                    toast("Runtime не импортирован: ${e.message ?: "ошибка архива"}")
                }
            }
        }.start()
    }

    private fun installBundledJavaRuntime(major: Int) {
        if (busy) { toast("Дождись завершения текущей операции"); return }
        val bundled = when (major) {
            17 -> Triple(
                "runtimes/jre17-android-arm64.tar.xz",
                "e162c860fe05ee4a4e4af7606437419879f6c748386a7b09fa77d10db6a64091",
                "jre17-android-arm64.tar.xz"
            )
            21 -> Triple(
                "runtimes/jre21-android-arm64.tar.xz",
                "8d41ec401ee59f7722df60ed991f81ad146e130452804bfdd8a05d3436f7bbfe",
                "jre21-android-arm64.tar.xz"
            )
            25 -> Triple(
                "runtimes/jre25-android-arm64.tar.xz",
                "d3eb7afe2240c26728a1bb440502c5f18ac3883e932d202dd7f0c9bcbbce4c37",
                "jre25-android-arm64.tar.xz"
            )
            else -> { toast("Встроенный Runtime для Java $major отсутствует"); return }
        }
        if (!android.os.Build.SUPPORTED_ABIS.contains("arm64-v8a")) {
            toast("Встроенные Runtime предназначены для Android ARM64")
            return
        }
        busy = true
        toast("Подготавливаем встроенную Java $major…")
        Thread {
            var archive: File? = null
            try {
                val target = File(cacheDir, bundled.third)
                archive = target
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                var copied = 0L
                assets.open(bundled.first).use { input ->
                    target.outputStream().buffered().use { output ->
                        val buffer = ByteArray(65536)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            copied += count
                            require(copied <= 60L * 1024 * 1024) { "Встроенный Runtime превышает лимит размера" }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                        }
                    }
                }
                val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                require(actualHash.equals(bundled.second, true)) {
                    "Проверка SHA-256 встроенной Java $major не пройдена"
                }
                runOnUiThread {
                    busy = false
                    toast("Java $major проверена. Устанавливаем…")
                    importJavaRuntime(Uri.fromFile(target))
                }
            } catch (e: Exception) {
                archive?.delete()
                runOnUiThread {
                    busy = false
                    toast("Не удалось установить встроенную Java $major: ${e.message ?: "ошибка"}")
                }
            }
        }.start()
    }

    private fun downloadOfficialJavaRuntime(major: Int) {
        if (busy) { toast("Дождись завершения текущей операции"); return }
        if (!android.os.Build.SUPPORTED_ABIS.contains("arm64-v8a")) {
            toast("Эти проверенные Runtime предназначены для Android ARM64")
            return
        }
        val release = when (major) {
            8 -> Triple(
                "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/download/jre8-android-arm64.tar.xz",
                "9a59124d9791957d55c68be664ab76831f336cf2e1e1cd4414220c6fdbf0e06d",
                "jre8-android-arm64.tar.xz"
            )
            17 -> Triple(
                "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/download/jre17-android-arm64.tar.xz",
                "e162c860fe05ee4a4e4af7606437419879f6c748386a7b09fa77d10db6a64091",
                "jre17-android-arm64.tar.xz"
            )
            21 -> Triple(
                "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/download/jre21-android-arm64.tar.xz",
                "8d41ec401ee59f7722df60ed991f81ad146e130452804bfdd8a05d3436f7bbfe",
                "jre21-android-arm64.tar.xz"
            )
            25 -> Triple(
                "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/download/jre25-android-arm64.tar.xz",
                "d3eb7afe2240c26728a1bb440502c5f18ac3883e932d202dd7f0c9bcbbce4c37",
                "jre25-android-arm64.tar.xz"
            )
            else -> { toast("Эта версия Java пока недоступна для автоматической загрузки"); return }
        }
        busy = true
        val progressDialog = android.app.ProgressDialog(this).apply {
            setTitle("JAVA $major • ANDROID ARM64")
            setMessage("Подключаемся к проверенному источнику…")
            setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL)
            max = 100
            progress = 0
            setCancelable(false)
            show()
        }
        Thread {
            var partial: File? = null
            var connection: HttpURLConnection? = null
            try {
                var current = URL(release.first)
                var connected = false
                for (redirect in 0..5) {
                    require(current.protocol.equals("https", true)) { "Разрешены только HTTPS-ссылки" }
                    val host = current.host.lowercase(java.util.Locale.ROOT)
                    require(host == "github.com" || host.endsWith(".githubusercontent.com")) {
                        "Переадресация на неизвестный хост: $host"
                    }
                    val candidate = (current.openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 15000
                        readTimeout = 30000
                        setRequestProperty("User-Agent", "NEXORA-BEDROCK/0.9.2")
                    }
                    val code = candidate.responseCode
                    if (code in 300..399) {
                        val location = candidate.getHeaderField("Location")
                            ?: error("Сервер вернул перенаправление без адреса")
                        current = URL(current, location)
                        candidate.disconnect()
                        continue
                    }
                    require(code == HttpURLConnection.HTTP_OK) { "Сервер вернул HTTP $code" }
                    connection = candidate
                    connected = true
                    break
                }
                require(connected && connection != null) { "Слишком много перенаправлений при загрузке Runtime" }
                val archive = File(cacheDir, release.third)
                partial = File(cacheDir, release.third + ".part")
                partial.delete()
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastReported = 0L
                val expectedBytes = connection!!.contentLengthLong
                runOnUiThread {
                    progressDialog.isIndeterminate = expectedBytes <= 0L
                    progressDialog.setMessage(
                        if (expectedBytes > 0L) "Загрузка: 0 / ${formatSize(expectedBytes)}"
                        else "Загрузка Runtime…"
                    )
                }
                connection!!.inputStream.use { input ->
                    partial.outputStream().buffered().use { output ->
                        val buffer = ByteArray(65536)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            downloaded += count
                            require(downloaded <= 100L * 1024 * 1024) { "Архив Runtime превышает лимит 100 МБ" }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                            if (downloaded - lastReported >= 512L * 1024 || downloaded == expectedBytes) {
                                lastReported = downloaded
                                val currentBytes = downloaded
                                val percent = if (expectedBytes > 0L)
                                    ((currentBytes * 100L) / expectedBytes).toInt().coerceIn(0, 100) else 0
                                runOnUiThread {
                                    if (expectedBytes > 0L) {
                                        progressDialog.isIndeterminate = false
                                        progressDialog.progress = percent
                                    }
                                    progressDialog.setMessage(
                                        if (expectedBytes > 0L) "Загрузка: ${formatSize(currentBytes)} / ${formatSize(expectedBytes)}"
                                        else "Загружено: ${formatSize(currentBytes)}"
                                    )
                                }
                            }
                        }
                    }
                }
                runOnUiThread {
                    progressDialog.isIndeterminate = true
                    progressDialog.setMessage("Проверяем SHA-256 архива…")
                }
                val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                require(actualHash.equals(release.second, true)) {
                    "SHA-256 не совпал. Архив удалён для безопасности."
                }
                if (archive.exists()) archive.delete()
                require(partial.renameTo(archive)) { "Не удалось сохранить проверенный архив" }
                partial = null
                connection?.disconnect()
                runOnUiThread {
                    progressDialog.dismiss()
                    busy = false
                    toast("Java $major загружена и проверена. Начинаем установку…")
                    importJavaRuntime(Uri.fromFile(archive))
                }
            } catch (e: Exception) {
                try { connection?.disconnect() } catch (_: Exception) {}
                partial?.delete()
                runOnUiThread {
                    progressDialog.dismiss()
                    busy = false
                    toast("Не удалось загрузить Java $major: ${e.message ?: "ошибка сети"}")
                }
            }
        }.start()
    }

    private fun testJavaRuntime(runtime: File, javaRelativePath: String) {
        val javaBin = try { File(runtime, javaRelativePath).canonicalFile } catch (_: Exception) {
            toast("Некорректный путь к Java Runtime"); return
        }
        if (!javaBin.path.startsWith(runtime.canonicalPath + File.separator) || !javaBin.isFile) {
            toast("Файл Java Runtime не найден"); return
        }
        toast("Проверяем запуск Java Runtime…")
        Thread {
            var process: Process? = null
            var jliProbe = "JLI/JVM: диагностика не запускалась"
            try {
                jliProbe = try {
                    val properties = File(runtime, "runtime.properties").takeIf { it.isFile }?.readLines().orEmpty()
                    val jliRelative = properties.firstOrNull { it.startsWith("libjli=") }?.substringAfter("=")?.trim().orEmpty()
                    val jvmRelative = properties.firstOrNull { it.startsWith("libjvm=") }?.substringAfter("=")?.trim().orEmpty()
                    val jliFile = if (jliRelative.isNotBlank()) File(runtime, jliRelative).canonicalFile
                        else runtime.walkTopDown().firstOrNull { it.isFile && it.name == "libjli.so" }?.canonicalFile
                    val jvmFile = if (jvmRelative.isNotBlank()) File(runtime, jvmRelative).canonicalFile
                        else runtime.walkTopDown().firstOrNull { it.isFile && it.name == "libjvm.so" }?.canonicalFile
                    val root = runtime.canonicalPath + File.separator
                    if (jliFile == null || jvmFile == null ||
                        !jliFile.path.startsWith(root) || jliFile.name != "libjli.so" ||
                        !jvmFile.path.startsWith(root) || jvmFile.name != "libjvm.so") {
                        "JLI/JVM: библиотеки не найдены или находятся вне выбранного Runtime"
                    } else {
                        AndroidNativeWindowBridge().nativeProbeJvm(jliFile.absolutePath, jvmFile.absolutePath)
                    }
                } catch (e: Exception) {
                    "JLI/JVM: диагностика не выполнена: ${e.message ?: "ошибка"}"
                }
                val javaBinDirectory = javaBin.parentFile?.absolutePath ?: runtime.canonicalPath
                val libraryDirs = runtime.walkTopDown()
                    .filter { it.isDirectory && it.listFiles()?.any { file -> file.isFile && file.extension == "so" } == true }
                    .map { it.absolutePath }.toList()
                val loaderPath = (libraryDirs + javaBinDirectory).distinct().joinToString(":")
                val launchedProcess = ProcessBuilder(javaBin.absolutePath, "-version")
                    .directory(runtime)
                    .redirectErrorStream(true)
                    .apply {
                        environment()["JAVA_HOME"] = runtime.absolutePath
                        environment()["PATH"] = javaBinDirectory + ":" + environment()["PATH"].orEmpty()
                        environment()["LD_LIBRARY_PATH"] = loaderPath + ":/system/lib64:/vendor/lib64:/vendor/lib64/hw"
                        environment()["HOME"] = filesDir.absolutePath
                        environment()["TMPDIR"] = cacheDir.absolutePath
                    }.start()
                process = launchedProcess
                val outputFuture = java.util.concurrent.FutureTask {
                    launchedProcess.inputStream.bufferedReader().use { it.readText() }.take(6000)
                }
                Thread(outputFuture, "nexora-java-runtime-output").apply {
                    isDaemon = true
                    start()
                }
                val completed = launchedProcess.waitFor(20, java.util.concurrent.TimeUnit.SECONDS)
                if (!completed) {
                    launchedProcess.destroyForcibly()
                    outputFuture.cancel(true)
                    error("Java Runtime не ответил за 20 секунд")
                }
                val output = try {
                    outputFuture.get(2, java.util.concurrent.TimeUnit.SECONDS)
                } catch (_: Exception) {
                    "Не удалось полностью прочитать вывод Java Runtime."
                }
                val code = launchedProcess.exitValue()
                runOnUiThread {
                    android.app.AlertDialog.Builder(this)
                        .setTitle(if (code == 0) "JAVA RUNTIME: OK" else "JAVA RUNTIME: ОШИБКА")
                        .setMessage(jliProbe + "\n\n" + (if (code == 0) "Runtime запустился. Это проверка Java, не запуск Minecraft.\n\n" else "Код завершения: $code\n\n") + output)
                        .setPositiveButton("ЗАКРЫТЬ", null).show()
                }
            } catch (e: Exception) {
                try { process?.destroyForcibly() } catch (_: Exception) {}
                runOnUiThread {
                    android.app.AlertDialog.Builder(this)
                        .setTitle("JAVA RUNTIME: ОШИБКА")
                        .setMessage(jliProbe + "\n\nНе удалось выполнить java -version: ${e.message ?: "ошибка"}")
                        .setPositiveButton("ЗАКРЫТЬ", null).show()
                }
            }
        }.start()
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
        if (intent == null) {
            toast("Minecraft Bedrock не установлен. Открываю официальный магазин.")
            openMinecraftStore()
            return
        }
        try {
            startActivity(intent)
            val prefs = getSharedPreferences("bedrock_versions", MODE_PRIVATE)
            prefs.edit()
                .putLong("last_launch", System.currentTimeMillis())
                .putInt("launch_count", prefs.getInt("launch_count", 0) + 1)
                .apply()
        } catch (_: Exception) {
            toast("Не удалось открыть Minecraft. Проверь разрешения и состояние приложения.")
        }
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
            importJavaRuntime(uri)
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
