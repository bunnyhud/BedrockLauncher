package dev.block.launcher

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.*
import java.io.File

class MainActivity : Activity() {
    private val game = "com.mojang.minecraftpe"
    private lateinit var body: LinearLayout
    private var tab = "ОБЗОР"
    private var busy = false
    private val bg = Color.rgb(19, 27, 20)
    private val surface = Color.rgb(34, 47, 35)
    private val surface2 = Color.rgb(43, 59, 43)
    private val green = Color.rgb(91, 174, 64)
    private val pale = Color.rgb(224, 239, 218)
    private val muted = Color.rgb(166, 190, 163)
    private val border = Color.rgb(12, 18, 13)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(color: Int, stroke: Int = border, radius: Int = 10) =
        GradientDrawable().apply { setColor(color); setStroke(dp(1), stroke); cornerRadius = dp(radius).toFloat() }
    private fun vertical() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun horizontal() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private fun text(value: String, size: Float = 14f, color: Int = pale, bold: Boolean = false) =
        TextView(this).apply {
            text = value; textSize = size; setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
    private fun action(value: String, primary: Boolean = false, onClick: () -> Unit) =
        Button(this).apply {
            text = value; isAllCaps = false; textSize = 13f; setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            background = shape(if (primary) green else surface2, if (primary) green else border, 8)
            setPadding(dp(12), 0, dp(12), 0)
            setOnClickListener { onClick() }
        }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        tab = state?.getString("tab") ?: "ОБЗОР"
        render()
    }
    override fun onSaveInstanceState(out: Bundle) {
        out.putString("tab", tab); super.onSaveInstanceState(out)
    }

    private fun render() {
        val root = vertical().apply { setBackgroundColor(bg); setPadding(dp(18), dp(10), dp(18), dp(10)); fitsSystemWindows = true }
        val header = horizontal()
        val avatar = FrameLayout(this).apply {
            background = shape(Color.rgb(45, 91, 43), green, 12)
            layoutParams = LinearLayout.LayoutParams(dp(54), dp(54))
        }
        avatar.addView(text("N", 34f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        }, FrameLayout.LayoutParams(-1, -1))
        header.addView(avatar)
        val brand = vertical().apply { setPadding(dp(12), 0, 0, 0) }
        brand.addView(text("NEXORA BEDROCK", 25f, pale, true))
        brand.addView(text("BEDROCK CONTENT MANAGER  •  v0.1.0", 10f, muted, true))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        val status = text(if (version() == null) "ИГРА НЕ НАЙДЕНА" else "MINECRAFT ${version()}", 11f, green, true)
        status.background = shape(surface, border, 7)
        status.setPadding(dp(12), dp(9), dp(12), dp(9))
        header.addView(status)
        root.addView(header)

        val navScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; setPadding(0, dp(12), 0, dp(8)) }
        val nav = horizontal()
        listOf("ОБЗОР", "СБОРКИ", "ДОПОЛНЕНИЯ", "РЕСУРСЫ", "МИРЫ", "СКИНЫ", "НАСТРОЙКИ").forEach { item ->
            val selected = tab == item
            nav.addView(TextView(this).apply {
                text = item; textSize = 11f; typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
                setTextColor(if (selected) Color.WHITE else muted); gravity = Gravity.CENTER
                background = shape(if (selected) green else surface, if (selected) green else border, 7)
                setPadding(dp(15), dp(11), dp(15), dp(11))
                setOnClickListener { if (tab != item) { tab = item; render() } }
            }, LinearLayout.LayoutParams(-2, dp(40)).apply { rightMargin = dp(6) })
        }
        navScroll.addView(nav); root.addView(navScroll)

        body = vertical()
        root.addView(ScrollView(this).apply { isFillViewport = true; addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        when (tab) {
            "ОБЗОР" -> overview()
            "СБОРКИ" -> library("СБОРКИ", listOf("mcpack", "mcaddon", "mcworld", "zip"))
            "ДОПОЛНЕНИЯ" -> library("ДОПОЛНЕНИЯ", listOf("mcaddon", "mcpack"))
            "РЕСУРСЫ" -> library("РЕСУРС-ПАКИ", listOf("mcpack"))
            "МИРЫ" -> library("МИРЫ", listOf("mcworld"))
            "СКИНЫ" -> library("СКИНЫ", listOf("png"))
            "НАСТРОЙКИ" -> settings()
        }
    }

    private fun addHeading(title: String, subtitle: String) {
        body.addView(text(title, 21f, pale, true))
        body.addView(text(subtitle, 12f, muted))
    }
    private fun card(content: LinearLayout) {
        content.background = shape(surface, border, 10)
        content.setPadding(dp(13), dp(10), dp(13), dp(10))
        body.addView(content, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
    }
    private fun overview() {
        addHeading("ТВОЯ БИБЛИОТЕКА MINECRAFT", "Управляй дополнениями, мирами и файлами в одном месте.")
        val hero = vertical()
        hero.addView(text("СОЗДАЙ СВОЙ МИР", 19f, Color.WHITE, true))
        hero.addView(text("Импортируй .mcpack, .mcaddon, .mcworld и PNG-скины. Файлы сохраняются в библиотеке лаунчера.", 12f, pale))
        val buttons = horizontal()
        buttons.addView(action("＋ ИМПОРТИРОВАТЬ", true) { chooseFile() }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { rightMargin = dp(6) })
        buttons.addView(action("▶ ОТКРЫТЬ ИГРУ") { launchGame() }, LinearLayout.LayoutParams(0, dp(46), 1f))
        hero.addView(buttons); card(hero)

        val files = importedFiles()
        val stats = horizontal()
        listOf("ФАЙЛЫ" to files.size.toString(), "MINECRAFT" to (version() ?: "НЕ НАЙДЕН"), "РЕЖИМ" to "OFFLINE").forEach { (k, v) ->
            val box = vertical().apply {
                background = shape(surface2, border, 8); setPadding(dp(10), dp(8), dp(10), dp(8))
                addView(text(k, 9f, muted, true)); addView(text(v, 14f, green, true))
            }
            stats.addView(box, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(7) })
        }
        body.addView(stats)
        body.addView(text("ПОСЛЕДНИЕ ИМПОРТЫ", 15f, pale, true).apply { setPadding(0, dp(14), 0, dp(5)) })
        showFiles(files.take(4))
        body.addView(text("Импортированный пакет хранится в библиотеке NEXORA. Нажми «Открыть», чтобы передать его официальному Minecraft.", 11f, muted))
    }
    private fun library(title: String, extensions: List<String>) {
        addHeading(title, "Локальные файлы и управление библиотекой.")
        body.addView(action("＋ ИМПОРТИРОВАТЬ", true) { chooseFile() })
        val files = importedFiles().filter { extensions.contains(it.extension.lowercase()) }
        body.addView(text("${files.size} ФАЙЛ(ОВ)", 11f, green, true).apply { setPadding(0, dp(12), 0, dp(6)) })
        showFiles(files)
    }
    private fun showFiles(files: List<File>) {
        if (files.isEmpty()) {
            val empty = vertical().apply {
                gravity = Gravity.CENTER
                addView(text("Здесь пока пусто", 17f, pale, true).apply { gravity = Gravity.CENTER })
                addView(text("Нажми «Импортировать», чтобы добавить контент.", 11f, muted).apply { gravity = Gravity.CENTER })
            }
            card(empty); return
        }
        files.forEach { file ->
            val row = horizontal().apply { background = shape(surface, border, 8); setPadding(dp(10), dp(6), dp(5), dp(6)) }
            val info = vertical()
            info.addView(text(file.name, 13f, pale, true))
            info.addView(text("${file.extension.uppercase()}  •  ${formatSize(file.length())}", 10f, muted))
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(action("ОТКРЫТЬ") { openInMinecraft(file) })
            row.addView(action("×") { confirmDelete(file) })
            body.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        }
    }
    private fun settings() {
        addHeading("НАСТРОЙКИ", "NEXORA BEDROCK • 0.1.0")
        val box = vertical()
        box.addView(text("Minecraft: ${version() ?: "не найден"}", 14f, pale, true))
        box.addView(text("Хранилище: внутренняя библиотека приложения", 12f, muted))
        box.addView(text("Импортированные файлы не устанавливаются автоматически. Лаунчер передаёт их официальной игре через Android.", 12f, muted))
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

    @Deprecated("Platform activity result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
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
                require(ext in listOf("mcpack", "mcaddon", "mcworld", "png", "zip")) {
                    "Поддерживаются .mcpack, .mcaddon, .mcworld, .png и .zip"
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
