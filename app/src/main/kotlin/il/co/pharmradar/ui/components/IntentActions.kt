package il.co.pharmradar.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri

object IntentActions {
    fun openUrl(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }
    }

    fun dialPhone(context: Context, phone: String) {
        val cleaned = phone.trim()
        if (cleaned.isEmpty()) return
        runCatching {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned"))
            context.startActivity(intent)
        }
    }
}
