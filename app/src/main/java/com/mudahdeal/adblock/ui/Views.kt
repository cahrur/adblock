package com.mudahdeal.adblock.ui

import android.content.Context
import android.view.View
import android.widget.TextView
import android.widget.Toast

/** Hanya menulis saat berubah, supaya layar tidak digambar ulang dan TalkBack tidak mengulang bacaan. */
fun TextView.showText(newText: String) {
    if (text.toString() != newText) text = newText
}

fun View.showIf(isVisible: Boolean) {
    visibility = if (isVisible) View.VISIBLE else View.GONE
}

fun Context.toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
