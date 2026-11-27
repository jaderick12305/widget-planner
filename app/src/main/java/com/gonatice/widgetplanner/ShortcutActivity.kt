package com.gonatice.widgetplanner

import android.app.Activity
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast

/**
 * Invisible activity that widget buttons launch. Deciding the target at tap time means a
 * widget keeps working if Gmail / Spotify / Claude is installed or removed later.
 * Starting another app from an activity also avoids background-launch restrictions
 * that apply to broadcast receivers.
 */
class ShortcutActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pkg = intent.getStringExtra(EXTRA_PACKAGE)
        val query = intent.getStringExtra(EXTRA_QUERY).orEmpty()
        when (intent.action) {
            ACTION_GMAIL_INBOX -> Launch.gmailInbox(this)
            ACTION_GMAIL_COMPOSE -> Launch.gmailCompose(this)
            ACTION_OPEN_APP -> if (pkg != null) Launch.appOrStore(this, pkg)
            ACTION_GOOGLE -> Launch.google(this, query)
            ACTION_CLAUDE -> Launch.claude(this, query)
        }
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE = "pkg"
        const val EXTRA_QUERY = "query"
        const val ACTION_GMAIL_INBOX = "com.gonatice.widgetplanner.GMAIL_INBOX"
        const val ACTION_GMAIL_COMPOSE = "com.gonatice.widgetplanner.GMAIL_COMPOSE"
        const val ACTION_OPEN_APP = "com.gonatice.widgetplanner.OPEN_APP"
        const val ACTION_GOOGLE = "com.gonatice.widgetplanner.GOOGLE"
        const val ACTION_CLAUDE = "com.gonatice.widgetplanner.CLAUDE"
    }
}

/** All outbound hand-offs, each with a fallback. Usable from any Activity context. */
object Launch {
    const val GMAIL = "com.google.android.gm"
    const val GOOGLE_APP = "com.google.android.googlequicksearchbox"
    const val CLAUDE_APP = "com.anthropic.claude"

    private fun tryStart(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    private fun web(context: Context, url: String): Boolean = tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    private fun launchIntent(context: Context, pkg: String): Intent? = context.packageManager.getLaunchIntentForPackage(pkg)

    fun gmailInbox(context: Context) {
        val ok = launchIntent(context, GMAIL)?.let { tryStart(context, it) } == true ||
            tryStart(context, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL)) ||
            web(context, "https://mail.google.com/")
        if (!ok) toast(context, "No email app or browser found")
    }

    fun gmailCompose(context: Context) {
        val mailto = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        val ok = tryStart(context, Intent(mailto).setPackage(GMAIL)) ||
            tryStart(context, Intent.createChooser(mailto, "Compose email with")) ||
            web(context, "https://mail.google.com/mail/?view=cm&fs=1")
        if (!ok) toast(context, "No email app or browser found")
    }

    fun appOrStore(context: Context, pkg: String) {
        val ok = launchIntent(context, pkg)?.let { tryStart(context, it) } == true ||
            tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))) ||
            web(context, "https://play.google.com/store/apps/details?id=$pkg")
        if (!ok) toast(context, "Couldn't open the app")
    }

    fun google(context: Context, query: String) {
        val ok = if (query.isBlank()) {
            launchIntent(context, GOOGLE_APP)?.let { tryStart(context, it) } == true ||
                web(context, "https://www.google.com/")
        } else {
            val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)
            tryStart(context, Intent(search).setPackage(GOOGLE_APP)) ||
                tryStart(context, search) ||
                web(context, "https://www.google.com/search?q=" + Uri.encode(query))
        }
        if (!ok) toast(context, "No browser found")
    }

    /**
     * Claude: with no text, opens the Claude app (or claude.ai). With text, opens
     * claude.ai/new?q=… which pre-fills the prompt; Android may hand that link to the app.
     */
    fun claude(context: Context, query: String) {
        val ok = if (query.isBlank()) {
            launchIntent(context, CLAUDE_APP)?.let { tryStart(context, it) } == true ||
                web(context, "https://claude.ai/new")
        } else {
            web(context, "https://claude.ai/new?q=" + Uri.encode(query))
        }
        if (!ok) toast(context, "No browser found")
    }

    fun isInstalled(context: Context, pkg: String): Boolean = launchIntent(context, pkg) != null

    private fun toast(context: Context, msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
}
