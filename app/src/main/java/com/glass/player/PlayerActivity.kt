package com.glass.player
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.*
import android.view.*
import android.widget.*
import org.json.JSONObject
import org.videolan.libvlc.*
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.net.*
import kotlin.concurrent.thread

class PlayerActivity : Activity() {
  private val prefs by lazy { getSharedPreferences("p", 0) }
  private lateinit var vlc: LibVLC
  private lateinit var mp: MediaPlayer
  private lateinit var video: VLCVideoLayout
  private lateinit var glow: ImageView
  private lateinit var panel: LinearLayout
  private lateinit var title: TextView
  private lateinit var time: TextView
  private lateinit var bar: SeekBar
  private lateinit var playBtn: Button
  private val ui = Handler(Looper.getMainLooper())
  private var scale = 0
  private var resume = 0L
  private var hideAt = 0L

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    intent.data?.let { Queue.items = listOf((it.lastPathSegment ?: "Video") to it.toString()); Queue.index = 0 }
    if (Queue.items.isEmpty()) { finish(); return }
    val black = prefs.getBoolean("black", false)
    vlc = LibVLC(this, arrayListOf("--network-caching=1500", "--freetype-background-opacity=0",
      "--freetype-color=${if (black) 0 else 16777215}", "--freetype-outline-color=${if (black) 16777215 else 0}",
      "--freetype-outline-thickness=2", "--freetype-rel-fontsize=${prefs.getInt("size", 16)}"))
    mp = MediaPlayer(vlc)
    val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
    glow = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_XY; alpha = 0.7f }
    video = VLCVideoLayout(this)
    root.addView(glow); root.addView(video)
    title = TextView(this).apply { typeface = font(); textSize = 24f; setTextColor(Color.WHITE) }
    time = TextView(this).apply { typeface = font(); setTextColor(Color.WHITE) }
    bar = SeekBar(this).apply { max = 1000; isFocusable = false }
    val row = LinearLayout(this)
    fun add(s: String, f: () -> Unit) = button(s) { hideAt = now() + 8000; f() }.also { row.addView(it, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) }) }
    add("⏮") { step(-1) }; add("-10s") { seek(-10000) }
    playBtn = add("Pause") { toggle() }
    add("+10s") { seek(10000) }; add("⏭") { step(1) }
    add("Audio") { tracks(true) }; add("Subtitles") { subtitles() }; add("More") { more() }
    lateinit var glowBtn: Button
    fun label() = if (prefs.getBoolean("ambient", true)) "Ambient: On" else "Ambient: Off"
    glowBtn = add(label()) { prefs.edit().putBoolean("ambient", !prefs.getBoolean("ambient", true)).apply(); ambient(); glowBtn.text = label() }
    panel = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; background = glass(28); setPadding(dp(24), dp(16), dp(24), dp(16))
      addView(title); addView(bar); addView(time)
      addView(HorizontalScrollView(this@PlayerActivity).apply { addView(row); setPadding(0, dp(8), 0, 0); clipToPadding = false })
    }
    root.addView(panel, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(24), 0, dp(24), dp(20)) })
    setContentView(root)
    ambient()
  }

  private fun now() = SystemClock.uptimeMillis()

  override fun onStart() {
    super.onStart()
    if (!::mp.isInitialized) return
    mp.attachViews(video, null, true, true)
    open(); ui.post(tick); ui.post(light); showPanel()
  }

  private fun open() {
    val (name, url) = Queue.items[Queue.index]
    title.text = name
    resume = prefs.getLong("pos:$url", 0)
    val media = Media(vlc, Uri.parse(url))
    media.setHWDecoderEnabled(true, false)
    mp.media = media; media.release(); mp.play()
    prefs.edit().putString("last", url).putString("lastName", name).apply()
  }

  private fun save() {
    val url = Queue.items[Queue.index].second
    if (mp.length > 0) prefs.edit().putLong("pos:$url", if (mp.time > mp.length * 0.95) 0 else mp.time).apply()
  }

  private fun step(d: Int) { save(); mp.stop(); Queue.index = (Queue.index + d + Queue.items.size) % Queue.items.size; open() }
  private fun seek(ms: Long) { if (mp.isSeekable) mp.time = (mp.time + ms).coerceIn(0, mp.length) }
  private fun toggle() { if (mp.isPlaying) mp.pause() else mp.play() }

  private val tick = object : Runnable {
    override fun run() {
      if (resume > 0 && mp.length > 0) { mp.time = resume; resume = 0 }
      fun f(ms: Long) = android.text.format.DateUtils.formatElapsedTime(ms / 1000)
      val len = mp.length
      time.text = if (len > 0) "${f(mp.time)} / ${f(len)}" else "Live"
      bar.progress = if (len > 0) (mp.time * 1000 / len).toInt() else 0
      playBtn.text = if (mp.isPlaying) "Pause" else "Play"
      if (mp.isPlaying && now() > hideAt) panel.visibility = View.GONE
      ui.postDelayed(this, 500)
    }
  }

  private fun texture(v: View): TextureView? = if (v is TextureView) v else
    (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { texture(g.getChildAt(it)) } }

  // Ambient light: a tiny copy of the frame, stretched behind the video
  private val light = object : Runnable {
    override fun run() {
      if (prefs.getBoolean("ambient", true)) texture(video)?.getBitmap(16, 9)?.let { b: Bitmap -> glow.setImageBitmap(b) }
      ui.postDelayed(this, 200)
    }
  }

  private fun ambient() {
    val on = prefs.getBoolean("ambient", true)
    video.scaleX = if (on) 0.86f else 1f; video.scaleY = video.scaleX
    glow.visibility = if (on) View.VISIBLE else View.GONE
  }

  private fun showPanel() { hideAt = now() + 8000; panel.visibility = View.VISIBLE; playBtn.requestFocus() }

  override fun dispatchKeyEvent(e: KeyEvent): Boolean {
    if (e.action == KeyEvent.ACTION_DOWN) {
      val k = e.keyCode
      if (k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) { toggle(); return true }
      if (panel.visibility != View.VISIBLE && k != KeyEvent.KEYCODE_BACK) {
        when (k) {
          KeyEvent.KEYCODE_DPAD_LEFT -> seek(-10000)
          KeyEvent.KEYCODE_DPAD_RIGHT -> seek(10000)
          KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { toggle(); showPanel() }
          KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> showPanel()
          else -> return super.dispatchKeyEvent(e)
        }
        return true
      }
      if (k == KeyEvent.KEYCODE_BACK && panel.visibility == View.VISIBLE) { panel.visibility = View.GONE; return true }
      hideAt = now() + 8000
    }
    return super.dispatchKeyEvent(e)
  }

  override fun onTouchEvent(e: MotionEvent): Boolean { showPanel(); return true }

  private fun tracks(audio: Boolean) {
    val t = (if (audio) mp.audioTracks else mp.spuTracks) ?: return toast("No tracks found")
    pick(if (audio) "Audio track" else "Subtitle track", t.map { it.name }) { if (audio) mp.setAudioTrack(t[it].id) else mp.setSpuTrack(t[it].id) }
  }

  private fun addSub(f: File) { mp.addSlave(IMedia.Slave.Type.Subtitle, Uri.fromFile(f), true) }

  private fun subtitles() = pick("Subtitles", listOf("Choose track", "Add from storage", "Search online",
    "Colour: white / black", "Text size", "Sync delay")) { i ->
    when (i) {
      0 -> tracks(false)
      1 -> browse(Environment.getExternalStorageDirectory())
      2 -> ask("OpenSubtitles API key", prefs.getString("key", "")!!) { key ->
        prefs.edit().putString("key", key).apply()
        ask("Language code (en, ml, hi, ta, ar, fr...)", prefs.getString("lang", "en")!!) { lang ->
          prefs.edit().putString("lang", lang).apply()
          ask("Movie or episode name", Queue.items[Queue.index].first.substringBeforeLast('.')) { search(key, lang, it) }
        }
      }
      3 -> pick("Colour", listOf("White", "Black")) { prefs.edit().putBoolean("black", it == 1).apply(); save(); recreate() }
      4 -> pick("Text size", listOf("Large", "Medium", "Small")) { prefs.edit().putInt("size", listOf(12, 16, 20)[it]).apply(); save(); recreate() }
      5 -> ask("Delay in milliseconds (negative is earlier)", "0") { mp.setSpuDelay((it.toLongOrNull() ?: 0) * 1000) }
    }
  }

  private fun browse(dir: File) {
    val list = dir.listFiles()?.filter { it.isDirectory || it.extension.lowercase() in listOf("srt", "ass", "ssa", "vtt", "sub") }
      ?.sortedBy { it.name.lowercase() } ?: emptyList()
    val up = dir.parentFile
    pick(dir.path, listOf("Up one level") + list.map { it.name }) { i ->
      if (i == 0) browse(up ?: dir) else list[i - 1].let { if (it.isDirectory) browse(it) else addSub(it) }
    }
  }

  private fun api(url: String, key: String, body: String? = null): JSONObject {
    val c = URL(url).openConnection() as HttpURLConnection
    c.setRequestProperty("Api-Key", key); c.setRequestProperty("User-Agent", "Ambient v1.0")
    c.setRequestProperty("Accept", "application/json")
    if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toByteArray()) } }
    return JSONObject(c.inputStream.bufferedReader().readText())
  }

  private fun <T> background(work: () -> T, done: (T) -> Unit) = thread {
    val r = runCatching(work)
    runOnUiThread { r.onSuccess(done).onFailure { toast("Subtitle request failed: ${it.message}") } }
  }

  private fun search(key: String, lang: String, q: String) {
    val base = "https://api.opensubtitles.com/api/v1"
    background({ api("$base/subtitles?languages=${lang.lowercase()}&query=${URLEncoder.encode(q.lowercase(), "UTF-8")}", key).getJSONArray("data") }) { data ->
      val found = (0 until data.length()).map { data.getJSONObject(it).getJSONObject("attributes") }.filter { it.getJSONArray("files").length() > 0 }
      if (found.isEmpty()) toast("No subtitles found. Try a shorter name") else pick("Results", found.map { it.optString("release") }) { i ->
        val id = found[i].getJSONArray("files").getJSONObject(0).getInt("file_id")
        background({
          val link = api("$base/download", key, "{\"file_id\":$id}").getString("link")
          File(cacheDir, "$id.srt").apply { writeBytes(URL(link).readBytes()) }
        }) { addSub(it) }
      }
    }
  }

  private fun more() = pick("More", listOf("Playback speed", "Picture size")) { i ->
    when (i) {
      0 -> { val s = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f); pick("Speed", s.map { "${it}x" }) { mp.rate = s[it] } }
      1 -> { val v = MediaPlayer.ScaleType.values(); scale = (scale + 1) % v.size; mp.videoScale = v[scale]; toast(v[scale].name.removePrefix("SURFACE_")) }
    }
  }

  override fun onStop() {
    super.onStop()
    if (!::mp.isInitialized) return
    ui.removeCallbacksAndMessages(null); save(); mp.stop(); mp.detachViews()
  }

  override fun onDestroy() { super.onDestroy(); if (::mp.isInitialized) { mp.release(); vlc.release() } }
}
