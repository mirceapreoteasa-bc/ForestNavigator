package org.forestnav.app

import android.content.Context
import android.content.DialogInterface
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat

/**
 * Every command in a dialog looks like a command button, never plain text.
 *
 *  - STOP : Cancel, Close, Discard, Leave as is, Replace. Yellow text on red, blue border.
 *  - GO   : OK, Save, Yes, Build, Navigate, Heal it, Save and exit ... Black text on lime, dark blue border.
 *  - FILE : (lists of files, when asked for). Black on yellow, red border.
 *  - NAVY : everything else, and each choice in a list. Yellow on navy, violet border.
 */
object DialogLook {
    enum class Kind { STOP, GO, FILE, NAVY }

    private const val RED = 0xFFC62828.toInt()
    private const val RED_PRESSED = 0xFFE53935.toInt()
    private const val BLUE = 0xFF1565C0.toInt()
    private const val YELLOW_TEXT = 0xFFFFEB3B.toInt()
    private const val LIME = 0xFFC6FF00.toInt()
    private const val LIME_PRESSED = 0xFF76FF03.toInt()
    private const val DARK_BLUE = 0xFF0D1B4C.toInt()
    private const val YELLOW = 0xFFFFD400.toInt()
    private const val YELLOW_PRESSED = 0xFFFFA000.toInt()
    private const val BORDER_RED = 0xFFD32F2F.toInt()
    private const val NAVY = 0xFF0D1B4C.toInt()
    private const val NAVY_PRESSED = 0xFF2A3F8F.toInt()
    private const val VIOLET = 0xFF8E24AA.toInt()
    private const val BLACK = 0xFF000000.toInt()

    /** Which look a dialog button gets, from its label. */
    fun kindFor(label: String): Kind {
        val l = label.trim().lowercase()
        return when {
            l in setOf("cancel", "close", "discard", "discard plan", "not now", "leave as is", "leave it", "replace") -> Kind.STOP
            l in setOf("ok", "save", "yes", "build", "add", "navigate", "choose", "next", "save it", "save and stop",
                "save and exit", "show it anyway", "export anyway", "try again", "choose a tolerance", "heal it",
                "do it", "arm the cut", "stage the cut") -> Kind.GO
            else -> Kind.NAVY
        }
    }

    private fun dp(ctx: Context, v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    private fun shape(ctx: Context, fill: Int, border: Int) = GradientDrawable().apply {
        setColor(fill)
        setStroke(dp(ctx, 3), border)
        cornerRadius = dp(ctx, 6).toFloat()
    }

    fun style(b: Button, kind: Kind) {
        val ctx = b.context
        data class Look(val fill: Int, val pressed: Int, val border: Int, val text: Int)
        val look = when (kind) {
            Kind.STOP -> Look(RED, RED_PRESSED, BLUE, YELLOW_TEXT)
            Kind.GO -> Look(LIME, LIME_PRESSED, DARK_BLUE, BLACK)
            Kind.FILE -> Look(YELLOW, YELLOW_PRESSED, BORDER_RED, BLACK)
            Kind.NAVY -> Look(NAVY, NAVY_PRESSED, VIOLET, YELLOW_TEXT)
        }
        // Material 3 paints its own tint over any background: clear it first.
        ViewCompat.setBackgroundTintList(b, null)
        b.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(ctx, look.pressed, look.border))
            addState(intArrayOf(), shape(ctx, look.fill, look.border))
        }
        b.setTextColor(look.text)
        b.isAllCaps = false
        b.setTypeface(b.typeface, Typeface.BOLD)
        b.stateListAnimator = null
        b.elevation = 0f
    }

    /** Gives the bottom buttons of a shown dialog the button looks. [navy]: labels kept NAVY. */
    fun styleButtons(d: AlertDialog, navy: Set<String> = emptySet()) {
        for (which in intArrayOf(AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL, AlertDialog.BUTTON_POSITIVE)) {
            val b = d.getButton(which) ?: continue
            if (b.visibility != View.VISIBLE) continue
            val label = b.text.toString()
            style(b, if (navy.any { it.equals(label, ignoreCase = true) }) Kind.NAVY else kindFor(label))
            val h = dp(b.context, 10)
            b.setPadding(h, 0, h, 0)
            b.minHeight = dp(b.context, 48); b.minimumHeight = b.minHeight
            (b.layoutParams as? ViewGroup.MarginLayoutParams)?.let { it.marginStart = dp(b.context, 6); b.layoutParams = it }
        }
    }
}

/**
 * AlertDialog.Builder whose dialogs come with button-look commands: the bottom buttons get
 * their look from the label, and a list from setItems becomes one button per choice
 * ([fileList] = yellow file buttons, else navy). [navy]: bottom-button labels kept NAVY,
 * e.g. the Cancel next to a red Delete.
 *
 * A caller that sets its own OnShowListener must call [DialogLook.styleButtons] in it.
 */
class StyledBuilder(
    ctx: Context,
    private val navy: Set<String> = emptySet(),
    private val fileList: Boolean = false,
) : AlertDialog.Builder(ctx) {
    private var items: Array<out CharSequence>? = null
    private var itemListener: DialogInterface.OnClickListener? = null

    override fun setItems(items: Array<out CharSequence>?, listener: DialogInterface.OnClickListener?): AlertDialog.Builder {
        this.items = items
        this.itemListener = listener
        return this
    }

    override fun setItems(itemsId: Int, listener: DialogInterface.OnClickListener?): AlertDialog.Builder =
        setItems(context.resources.getTextArray(itemsId), listener)

    override fun create(): AlertDialog {
        val list = items
        var dialog: AlertDialog? = null
        if (list != null) {
            val ctx = context
            val dp = ctx.resources.displayMetrics.density
            val column = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((16 * dp).toInt(), (6 * dp).toInt(), (16 * dp).toInt(), (6 * dp).toInt())
            }
            list.forEachIndexed { i, text ->
                val b = Button(ctx).apply {
                    this.text = text
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                    textSize = 16f
                    minHeight = (48 * dp).toInt(); minimumHeight = minHeight
                    setPadding((14 * dp).toInt(), (6 * dp).toInt(), (14 * dp).toInt(), (6 * dp).toInt())
                }
                DialogLook.style(b, if (fileList) DialogLook.Kind.FILE else DialogLook.Kind.NAVY)
                b.setOnClickListener {
                    val d = dialog ?: return@setOnClickListener
                    itemListener?.onClick(d, i)
                    d.dismiss()
                }
                column.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = (6 * dp).toInt() })
            }
            setView(ScrollView(ctx).apply { addView(column) })
        }
        val d = super.create()
        dialog = d
        d.setOnShowListener { DialogLook.styleButtons(d, navy) }
        return d
    }
}
