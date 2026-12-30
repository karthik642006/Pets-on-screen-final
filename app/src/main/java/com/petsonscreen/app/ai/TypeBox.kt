package com.petsonscreen.app.ai

import android.content.Context
import android.graphics.Color
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** Focus only after the user chooses typing. Keep touch outside the panel available. */
internal class TypeBox(private val panel:LinearLayout, private val wm:WindowManager,
                       private val params:WindowManager.LayoutParams,
                       private val onTyping:()->Unit, private val submit:(String)->Unit) {
    private val context = panel.context
    private val keyboard = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    private val field = EditText(context).apply {
        hint = "Ask your pet"
        setTextColor(Color.WHITE)
        setHintTextColor(Color.LTGRAY)
        setSingleLine(true)
        filters = arrayOf(InputFilter.LengthFilter(500))
        imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        visibility = View.GONE
    }
    private val button = TextView(context).apply {
        text = "Type instead"
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        minHeight = (48 * resources.displayMetrics.density).toInt()
        val padH = (12 * resources.displayMetrics.density).toInt()
        setPadding(padH, 0, padH, 0)
        isFocusable = true
    }
    init {
        panel.addView(field)
        panel.addView(button)
        button.setOnClickListener { if (field.visibility == View.VISIBLE) send() else open() }
        field.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_SEND) { send(); true } else false
        }
    }
    fun open() {
        if (!panel.isAttachedToWindow) return
        onTyping()
        params.flags = (params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()) or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        params.y = minOf(params.y, (48 * context.resources.displayMetrics.density).toInt())
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        field.visibility = View.VISIBLE
        button.visibility = View.VISIBLE
        button.text = "Send"
        runCatching { wm.updateViewLayout(panel, params) }
        field.requestFocus()
        field.post { if (field.isAttachedToWindow) keyboard?.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT) }
    }
    fun reset() {
        if (field.visibility == View.VISIBLE) {
            keyboard?.hideSoftInputFromWindow(field.windowToken, 0)
            field.clearFocus()
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            runCatching { wm.updateViewLayout(panel, params) }
        }
        field.text?.clear()
        field.visibility = View.GONE
        button.text = "Type instead"
        button.visibility = View.VISIBLE
    }
    private fun send() {
        val value = field.text.toString().trim()
        if (value.isEmpty() || field.visibility != View.VISIBLE) return
        hide()
        submit(value)
    }
    fun hide() {
        if (field.visibility == View.VISIBLE) {
            keyboard?.hideSoftInputFromWindow(field.windowToken, 0)
            field.clearFocus()
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            runCatching { wm.updateViewLayout(panel, params) }
        }
        field.visibility = View.GONE
        button.visibility = View.GONE
    }
}
