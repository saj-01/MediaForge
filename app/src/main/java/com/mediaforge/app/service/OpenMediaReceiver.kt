package com.mediaforge.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.mediaforge.app.converter.OpenMediaHelper

class OpenMediaReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_OPEN_MEDIA) return
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_URI)
        }
        val mimeType = intent.getStringExtra(EXTRA_MIME_TYPE)
        OpenMediaHelper.openMediaUri(context, uri, mimeType)
    }

    companion object {
        const val ACTION_OPEN_MEDIA = "com.mediaforge.app.action.OPEN_MEDIA"
        const val EXTRA_URI = "extra_uri"
        const val EXTRA_MIME_TYPE = "extra_mime_type"

        fun createIntent(context: Context, uri: Uri, mimeType: String): Intent {
            return Intent(context, OpenMediaReceiver::class.java).apply {
                action = ACTION_OPEN_MEDIA
                putExtra(EXTRA_URI, uri)
                putExtra(EXTRA_MIME_TYPE, mimeType)
            }
        }
    }
}
