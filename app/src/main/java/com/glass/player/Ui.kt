package com.glass.player
import android.app.*
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.*
import android.widget.*

object Queue { var items = listOf<Pair<String, String>>(); var index = 0 }
fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

private var cached: android.graphics.Typeface? = null
fun Context.font() = cached ?: android.graphics.Typeface.createFromAsset(assets, "pacifico.ttf").also { cached = it }

fun Context.glass(r: Int = 24) = GradientDrawable(GradientDrawable.Orientation.TL_BR,
  intArrayOf(0x55FFFFFF, 0x18FFFFFF, 0x30FFFFFF)).apply { cornerRadius = dp(r).toFloat(); setStroke(dp(1), 0x70FFFFFF) }

fun Context.button(label: String, click: () -> Unit) = Button(this).apply {
  text = label; typeface = font(); isAllCaps = false; textSize = 15f; stateListAnimator = null
  setPadding(dp(18), dp(10), dp(18), dp(10))
  background = StateListDrawable().apply {
    addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(24).toFloat() })
    addState(intArrayOf(), glass())
  }
  setTextColor(Color.WHITE)
  setOnFocusChangeListener { v, f -> setTextColor(if (f) Color.BLACK else Color.WHITE); v.animate().scaleX(if (f) 1.07f else 1f).scaleY(if (f) 1.07f else 1f) }
  setOnClickListener { click() }
}
fun Activity.pick(title: String, names: List<String>, on: (Int) -> Unit) {
  AlertDialog.Builder(this).setTitle(title).setItems(names.toTypedArray()) { _, i -> on(i) }.show()
}
fun Activity.ask(title: String, initial: String, on: (String) -> Unit) {
  val e = EditText(this).apply { setText(initial); setSingleLine() }
  AlertDialog.Builder(this).setTitle(title).setView(e).setPositiveButton("OK") { _, _ -> on(e.text.toString().trim()) }.show()
}
fun Activity.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
