package com.example.motivational.qoutes.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.annotation.StringRes
import com.example.motivational.qoutes.BuildConfig
import com.example.motivational.qoutes.R

/** A place a card can be sent to. Every package here must also be in <queries> in the manifest. */
data class ShareTarget(
    val id: String,
    val packageName: String,
    val size: CardSize,
    val kind: Kind = Kind.SEND,
    @StringRes val label: Int? = null,
) {
    enum class Kind { SEND, INSTAGRAM_STORY, FACEBOOK_STORY }

    /** Stories only accept 9:16, whatever is on screen. */
    val fixedSize get() = kind != Kind.SEND
}

class InstalledTarget(val target: ShareTarget, val name: CharSequence, val icon: Drawable)

object ShareTargets {
    val all = listOf(
        ShareTarget("whatsapp", "com.whatsapp", CardSize.STORY),
        ShareTarget("instagram_story", "com.instagram.android", CardSize.STORY, ShareTarget.Kind.INSTAGRAM_STORY, R.string.target_instagram_story),
        ShareTarget("instagram", "com.instagram.android", CardSize.POST),
        ShareTarget("facebook_story", "com.facebook.katana", CardSize.STORY, ShareTarget.Kind.FACEBOOK_STORY, R.string.target_facebook_story),
        ShareTarget("facebook", "com.facebook.katana", CardSize.POST),
        ShareTarget("whatsapp_business", "com.whatsapp.w4b", CardSize.STORY),
        ShareTarget("telegram", "org.telegram.messenger", CardSize.POST),
        ShareTarget("x", "com.twitter.android", CardSize.POST),
        ShareTarget("pinterest", "com.pinterest", CardSize.PIN),
        ShareTarget("snapchat", "com.snapchat.android", CardSize.STORY),
        ShareTarget("tiktok", "com.zhiliaoapp.musically", CardSize.STORY),
    )

    /** What this phone has, with the ones this person used last in front. */
    fun installed(context: Context, recent: List<String>): List<InstalledTarget> {
        val manager = context.packageManager
        return order(all.filter { usable(it) }, recent).mapNotNull { target ->
            try {
                val info = manager.getApplicationInfo(target.packageName, 0)
                InstalledTarget(
                    target,
                    target.label?.let(context::getString) ?: manager.getApplicationLabel(info),
                    manager.getApplicationIcon(info),
                )
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }
    }

    internal fun order(targets: List<ShareTarget>, recent: List<String>): List<ShareTarget> =
        targets.sortedBy { target -> recent.indexOf(target.id).let { if (it < 0) Int.MAX_VALUE else it } }

    /** Meta refuses Stories shares that do not carry a Meta app id (gradle.properties: metaAppId). */
    internal fun usable(target: ShareTarget, metaAppId: String = BuildConfig.META_APP_ID) =
        target.kind == ShareTarget.Kind.SEND || metaAppId.isNotBlank()
}

object ShareIntents {
    const val MIME = "image/jpeg"

    fun to(
        context: Context, target: ShareTarget, card: Uri, caption: String, mime: String = MIME
    ): Intent = when (target.kind) {
        ShareTarget.Kind.SEND -> send(context, card, caption, mime).setPackage(target.packageName)

        ShareTarget.Kind.INSTAGRAM_STORY -> Intent("com.instagram.share.ADD_TO_STORY")
            .setDataAndType(card, mime)
            .setPackage(target.packageName)
            .putExtra("source_application", BuildConfig.META_APP_ID)
            .granting(context, card)

        ShareTarget.Kind.FACEBOOK_STORY -> Intent("com.facebook.stories.ADD_TO_STORY")
            .setDataAndType(card, mime)
            .setPackage(target.packageName)
            .putExtra("com.facebook.platform.extra.APPLICATION_ID", BuildConfig.META_APP_ID)
            .granting(context, card)
    }

    fun chooser(context: Context, card: Uri, caption: String, mime: String = MIME): Intent =
        Intent.createChooser(send(context, card, caption, mime), context.getString(R.string.share_chooser))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    private fun send(context: Context, card: Uri, caption: String, mime: String): Intent = Intent(Intent.ACTION_SEND)
        .setType(mime)
        .putExtra(Intent.EXTRA_STREAM, card)
        .putExtra(Intent.EXTRA_TEXT, caption)
        .granting(context, card)

    /** The clip carries the read permission. Newer Android no longer grants it from EXTRA_STREAM. */
    private fun Intent.granting(context: Context, card: Uri): Intent = apply {
        clipData = ClipData.newUri(context.contentResolver, "Quote", card)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
