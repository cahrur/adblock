package com.mudahdeal.adblock.ui

import android.app.Activity
import android.app.AlertDialog
import android.text.format.DateUtils
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.TextView
import com.mudahdeal.adblock.R
import com.mudahdeal.adblock.security.PinLock
import kotlin.concurrent.thread

/** Meminta PIN sebelum tindakan yang melonggarkan blokir. [onClosed] dipanggil setiap dialog PIN ditutup. */
class PinGate(private val activity: Activity, private val lock: PinLock, private val onClosed: () -> Unit) {

    fun require(action: () -> Unit) {
        if (!lock.isEnabled) {
            action()
            return
        }
        val view = activity.layoutInflater.inflate(R.layout.dialog_pin, null)
        view.findViewById<View>(R.id.pin_repeat).visibility = View.GONE
        showDialog(R.string.pin_enter, null, R.string.continue_action, view) { dialog -> checkPin(dialog, view, action) }
    }

    fun createPin() {
        val view = activity.layoutInflater.inflate(R.layout.dialog_pin, null)
        val input = view.findViewById<EditText>(R.id.pin)
        val repeat = view.findViewById<EditText>(R.id.pin_repeat)
        showDialog(R.string.pin_create, R.string.pin_create_message, R.string.save, view) { dialog ->
            val pin = input.text.toString()
            when {
                !PinLock.isValid(pin) -> showError(view, activity.getString(R.string.pin_invalid))
                pin != repeat.text.toString() -> showError(view, activity.getString(R.string.pin_mismatch))
                else -> savePin(dialog, pin)
            }
        }
    }

    /** Hash PIN sengaja lambat, jadi dihitung di luar thread UI. */
    private fun checkPin(dialog: AlertDialog, view: View, action: () -> Unit) {
        val input = view.findViewById<EditText>(R.id.pin)
        val button = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        val pin = input.text.toString()
        button.isEnabled = false
        thread(name = "pin-check") {
            val isCorrect = lock.verify(pin)
            val waitMs = lock.remainingWaitMs()
            activity.runOnUiThread {
                if (!dialog.isShowing) return@runOnUiThread
                button.isEnabled = true
                if (isCorrect) {
                    dialog.dismiss()
                    action()
                } else {
                    input.text.clear()
                    showError(view, failureMessage(waitMs))
                }
            }
        }
    }

    private fun showError(view: View, message: String) = view.findViewById<TextView>(R.id.pin_error).run {
        showIf(true)
        text = message
    }

    private fun failureMessage(waitMs: Long): String {
        if (waitMs == 0L) return activity.getString(R.string.pin_wrong)
        val seconds = (waitMs + DateUtils.SECOND_IN_MILLIS - 1) / DateUtils.SECOND_IN_MILLIS
        return activity.getString(R.string.pin_wait, DateUtils.formatElapsedTime(seconds))
    }

    private fun savePin(dialog: AlertDialog, pin: String) {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
        thread(name = "pin-save") {
            lock.setPin(pin)
            activity.runOnUiThread {
                if (dialog.isShowing) dialog.dismiss()
                activity.toast(R.string.pin_saved)
            }
        }
    }

    private fun showDialog(title: Int, message: Int?, confirm: Int, view: View, onConfirm: (AlertDialog) -> Unit) {
        val dialog = AlertDialog.Builder(activity)
            .setTitle(title)
            .apply { if (message != null) setMessage(message) }
            .setView(view)
            .setPositiveButton(confirm, null)
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { onClosed() }
            .create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dialog.show()
        view.findViewById<View>(R.id.pin).requestFocus()
        // Dipasang setelah tampil supaya dialog tidak langsung tertutup saat PIN salah.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { onConfirm(dialog) }
    }
}
