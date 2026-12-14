package com.glass.player
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.widget.*
import java.io.File
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : Activity() {
  private val prefs by lazy { getSharedPreferences("p", 0) }

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    requestPermissions(arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE), 1)
    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Color.BLACK) }
    col.addView(TextView(this).apply { text = "Ambient"; typeface = font(); textSize = 40f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(24)) })
    fun add(s: String, f: () -> Unit) = col.addView(button(s, f), LinearLayout.LayoutParams(dp(340), -2).apply { setMargins(0, dp(6), 0, dp(6)) })
    add("Continue watching") { val u = prefs.getString("last", null); if (u == null) toast("Nothing played yet") else play(listOf(prefs.getString("lastName", "Video")!! to u), 0) }
    add("Browse files and USB") { volumes() }
    add("IPTV playlist") { ask("M3U playlist URL", prefs.getString("m3u", "")!!) { load(it) } }
    add("Open stream URL") { ask("Stream URL", "http://") { play(listOf("Stream" to it), 0) } }
    setContentView(col)
  }

  private fun volumes() {
    val roots = (listOf(Environment.getExternalStorageDirectory()) +
      getExternalFilesDirs(null).filterNotNull().map { File(it.path.substringBefore("/Android/")) }).distinctBy { it.path }
    pick("Storage", roots.map { it.path }) { browse(roots[it]) }
  }

  private fun browse(dir: File) {
    val types = "mp4 mkv avi mov webm flv wmv ts m2ts mpg mpeg 3gp m4v vob ogv rmvb mp3 flac aac m4a wav ogg opus m3u m3u8".split(" ")
    val list = dir.listFiles()?.filter { !it.name.startsWith(".") && (it.isDirectory || it.extension.lowercase() in types) }
      ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
    if (list.isEmpty()) return toast("No media here, or storage permission is off")
    pick(dir.path, list.map { if (it.isDirectory) "📁 ${it.name}" else it.name }) { i ->
      val f = list[i]
      when {
        f.isDirectory -> browse(f)
        f.extension.lowercase().startsWith("m3u") -> show(parse(f.readText()))
        else -> { val media = list.filter { it.isFile }; play(media.map { it.name to Uri.fromFile(it).toString() }, media.indexOf(f)) }
      }
    }
  }

  private fun load(url: String) {
    toast("Loading playlist")
    thread {
      val r = runCatching { parse(URL(url).readText()) }
      runOnUiThread { r.onSuccess { prefs.edit().putString("m3u", url).apply(); show(it) }.onFailure { toast("Could not load playlist: ${it.message}") } }
    }
  }

  private fun parse(text: String): List<Pair<String, String>> {
    var name = ""
    return text.lines().map { it.trim() }.mapNotNull {
      when {
        it.startsWith("#EXTINF") -> { name = it.substringAfterLast(","); null }
        it.isEmpty() || it.startsWith("#") -> null
        else -> (name.ifEmpty { it } to it).also { name = "" }
      }
    }
  }

  private fun show(all: List<Pair<String, String>>) {
    if (all.isEmpty()) return toast("Playlist has no channels")
    ask("Search ${all.size} channels (blank shows all)", "") { q ->
      val list = all.filter { it.first.contains(q, true) }
      pick("Channels", list.map { it.first }) { play(list, it) }
    }
  }

  private fun play(list: List<Pair<String, String>>, i: Int) {
    Queue.items = list; Queue.index = i
    startActivity(Intent(this, PlayerActivity::class.java))
  }
}
