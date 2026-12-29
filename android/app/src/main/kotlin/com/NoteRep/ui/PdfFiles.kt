package com.NoteRep.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

private fun Context.uriFor(file: File): Uri = FileProvider.getUriForFile(this, "$packageName.files", file)

fun Context.openPdf(file: File) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uriFor(file), "application/pdf")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startSafely(intent, "No app on this phone can open PDF files yet.")
}

fun Context.sharePdf(file: File) {
    val uri = uriFor(file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/pdf")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(file.name, uri)
    startSafely(Intent.createChooser(send, "Share"), "Nothing on this phone can share this file.")
}

fun Context.openLink(url: String) = startSafely(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "No web browser found.")

private fun Context.startSafely(intent: Intent, problem: String) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, problem, Toast.LENGTH_LONG).show()
    }
}
