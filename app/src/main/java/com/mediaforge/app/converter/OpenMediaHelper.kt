package com.mediaforge.app.converter

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

object OpenMediaHelper {

    fun openMediaUri(
        context: Context,
        uri: Uri?,
        mimeType: String?
    ) {
        if (uri == null) {
            Toast.makeText(context, "Output file URI is unavailable.", Toast.LENGTH_SHORT).show()
            return
        }

        val resolvedMime = mimeType ?: "video/*"
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, resolvedMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        try {
            context.startActivity(viewIntent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                context,
                "No compatible media player installed for $resolvedMime.",
                Toast.LENGTH_SHORT
            ).show()
        } catch (_: SecurityException) {
            Toast.makeText(
                context,
                "Unable to open output media file.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun shareMediaUri(
        context: Context,
        uri: Uri?,
        mimeType: String?
    ) {
        if (uri == null) {
            Toast.makeText(context, "Output file URI is unavailable.", Toast.LENGTH_SHORT).show()
            return
        }

        val resolvedMime = mimeType ?: "video/*"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = resolvedMime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Share media").apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                context,
                "No app available to share $resolvedMime.",
                Toast.LENGTH_SHORT
            ).show()
        } catch (_: SecurityException) {
            Toast.makeText(
                context,
                "Unable to share output media file.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
