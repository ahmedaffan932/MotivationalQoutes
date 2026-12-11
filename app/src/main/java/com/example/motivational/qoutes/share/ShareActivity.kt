package com.example.motivational.qoutes.share

import android.Manifest
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.data.QuoteIds
import com.example.motivational.qoutes.databinding.ActivityShareBinding
import com.example.motivational.qoutes.databinding.ItemDesignBinding
import com.example.motivational.qoutes.databinding.ItemShareTargetBinding
import com.example.motivational.qoutes.ui.drawBehindBars
import com.example.motivational.qoutes.ui.padForBars
import com.example.motivational.qoutes.ui.screenSize
import com.example.motivational.qoutes.utils.Clipboard
import com.example.motivational.qoutes.utils.Events
import com.example.motivational.qoutes.utils.Prefs
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** A live card, a row of designs and a row of places to send it. */
class ShareActivity : AppCompatActivity() {
    private lateinit var binding: ActivityShareBinding
    private val model: ShareViewModel by viewModels()
    private val prefs by lazy { Prefs.get(this) }
    private val designs = DesignAdapter()
    private var busy: Job? = null

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) lifecycleScope.launch {
            if (model.usePhoto(uri)) designs.refresh() else toast(R.string.photo_failed)
        }
    }

    private val askStorage = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) saveImage() else toast(R.string.storage_needed)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        drawBehindBars()
        super.onCreate(savedInstanceState)
        binding = ActivityShareBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForBars(top = true, bottom = true)

        val quoteId = intent.getLongExtra(EXTRA_QUOTE_ID, 0L)
        val isWeek = intent.getBooleanExtra(EXTRA_WEEK, false)
        if (isWeek) binding.heading.setText(R.string.share_week)
        binding.btnClose.setOnClickListener { finish() }
        setUpSizes()
        binding.designs.adapter = designs
        binding.targets.adapter = TargetAdapter(
            ShareTargets.installed(this, prefs.recentShareTargets).map { app ->
                Action(app.name, icon = app.icon) { send(app.target) }
            } + listOf(
                Action(getString(R.string.share_save_image), R.drawable.ic_download) { saveWithPermission() },
                Action(getString(R.string.share_copy_text), R.drawable.ic_copy) { copyText() },
                Action(getString(R.string.share_wallpaper), R.drawable.ic_wallpaper) { chooseWallpaper() },
                Action(getString(R.string.share_more), R.drawable.ic_share_menu) { sendAnywhere() },
            )
        )

        model.preview.observe(this) { binding.preview.setImageBitmap(it) }
        model.quote.observe(this) { quote ->
            if (quote == null) {
                // An old notification can point at a quote that has since left the library.
                toast(R.string.quote_gone)
                finish()
                return@observe
            }
            binding.preview.contentDescription = quote.asText()
            designs.refresh()
        }
        if (isWeek) model.loadWeek() else model.load(quoteId)

        if (savedInstanceState == null) {
            Events.log(
                this, Events.SHARE_OPEN,
                "quote_id" to if (isWeek) "week" else QuoteIds.label(quoteId),
                "from" to intent.getStringExtra(EXTRA_FROM)
            )
        }
    }

    private fun setUpSizes() {
        val sizes = listOf(
            R.string.format_story to CardSize.STORY,
            R.string.format_post to CardSize.POST,
            R.string.format_square to CardSize.SQUARE,
        )
        sizes.forEach { (label, size) ->
            binding.sizes.addTab(binding.sizes.newTab().setText(label), !model.asVideo && size == model.size)
        }
        binding.sizes.addTab(binding.sizes.newTab().setText(R.string.format_video), model.asVideo)
        fun choose(position: Int) {
            model.asVideo = position == sizes.size
            model.choose(sizes.getOrNull(position)?.second ?: CardSize.STORY)
            renderVideo()
        }
        binding.sizes.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = choose(tab.position)
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = choose(tab.position)
        })
        renderVideo()
    }

    private fun renderVideo() {
        binding.videoMark.isVisible = model.asVideo
    }

    // --- actions ------------------------------------------------------------------------------

    /** One export at a time, so an impatient double tap does not open two apps. */
    private fun whenReady(block: suspend () -> Unit) {
        if (model.quote.value == null || busy?.isActive == true) return
        busy = lifecycleScope.launch {
            binding.progress.isVisible = true
            try {
                block()
            } finally {
                binding.progress.isVisible = false
            }
        }
    }

    /** The film for the video tab, or null after saying that it could not be made. */
    private suspend fun film(): Uri? = try {
        model.video()
    } catch (e: IOException) {
        Log.w("ShareActivity", "No video", e)
        toast(R.string.video_failed)
        null
    }

    private fun send(target: ShareTarget) = whenReady {
        val video = model.asVideo
        val mime = if (video) CardVideo.MIME else ShareIntents.MIME
        val size = if (video) CardSize.STORY
        else if (target.fixedSize || !model.sizeChosen) target.size else model.size
        val card = if (video) film() ?: return@whenReady else model.cardFile(size)
        val caption = model.caption(target.id)
        prefs.recentShareTargets = (listOf(target.id) + prefs.recentShareTargets).distinct()
        log(Events.SHARE_TARGET, size, "target" to target.id)
        model.shared()
        val intent = ShareIntents.to(this, target, card, caption, mime)
        if (target.fixedSize) {
            // Stories read the card by URI, outside the usual ACTION_SEND handling.
            grantUriPermission(target.packageName, card, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            toast(R.string.share_failed)
            startActivity(ShareIntents.chooser(this, card, caption, mime))
        } catch (_: SecurityException) {
            toast(R.string.share_failed)
            startActivity(ShareIntents.chooser(this, card, caption, mime))
        }
    }

    private fun sendAnywhere() = whenReady {
        val mime = if (model.asVideo) CardVideo.MIME else ShareIntents.MIME
        val card = if (model.asVideo) film() ?: return@whenReady else model.cardFile(model.size)
        log(Events.SHARE_TARGET, model.size, "target" to "chooser")
        model.shared()
        startActivity(ShareIntents.chooser(this, card, model.caption("chooser"), mime))
    }

    private fun saveWithPermission() {
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (CardFiles.needsStoragePermission && ContextCompat.checkSelfPermission(this, permission)
            != PackageManager.PERMISSION_GRANTED
        ) askStorage.launch(permission) else saveImage()
    }

    private fun saveImage() = whenReady {
        val video = model.asVideo
        try {
            if (video) {
                film() ?: return@whenReady
                val file = model.videoFile()
                withContext(Dispatchers.IO) {
                    CardFiles.saveVideoToGallery(this@ShareActivity, file, model.fileName(CardSize.STORY))
                }
            } else {
                val card = model.card(model.size)
                withContext(Dispatchers.IO) {
                    CardFiles.saveToGallery(this@ShareActivity, card, model.fileName(model.size))
                }
            }
            log(Events.SHARE_SAVE, model.size)
            toast(R.string.image_saved)
        } catch (_: IOException) {
            toast(R.string.image_save_failed)
        }
    }

    private fun copyText() {
        if (model.quote.value == null) return
        Clipboard.copy(this, model.caption("copy"))
        log(Events.SHARE_TARGET, model.size, "target" to "copy")
        toast(R.string.quote_copied)
    }

    private fun chooseWallpaper() {
        val choices = listOf(
            R.string.wallpaper_home to WallpaperManager.FLAG_SYSTEM,
            R.string.wallpaper_lock to WallpaperManager.FLAG_LOCK,
            R.string.wallpaper_both to (WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK),
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.share_wallpaper)
            .setItems(choices.map { getString(it.first) }.toTypedArray()) { _, i -> setWallpaper(choices[i].second) }
            .show()
    }

    private fun setWallpaper(where: Int) = whenReady {
        val (width, height) = screenSize()
        val size = CardSize.wallpaper(width, height)
        val card = model.card(size)
        val done = withContext(Dispatchers.IO) {
            try {
                WallpaperManager.getInstance(this@ShareActivity).setBitmap(card, null, true, where) != 0
            } catch (_: IOException) {
                false
            } catch (_: SecurityException) {
                false // blocked by a work profile or parental control
            }
        }
        if (done) log(Events.SHARE_TARGET, size, "target" to "wallpaper")
        toast(if (done) R.string.wallpaper_set else R.string.wallpaper_failed)
    }

    private fun log(event: String, size: CardSize, vararg more: Pair<String, Any?>) = Events.log(
        this, event,
        "design" to model.design.id,
        "size" to if (model.asVideo) "video" else size.name,
        "quote_id" to model.quote.value?.let { QuoteIds.label(it.id) },
        *more,
    )

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    // --- rows ---------------------------------------------------------------------------------

    private inner class DesignAdapter : RecyclerView.Adapter<DesignAdapter.Holder>() {
        private val items = listOf(CardDesigns.ownPhoto) + CardDesigns.all

        inner class Holder(val row: ItemDesignBinding) : RecyclerView.ViewHolder(row.root) {
            var drawing: Job? = null
        }

        fun refresh() = notifyDataSetChanged()

        override fun getItemCount() = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemDesignBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val design = items[position]
            val pickFirst = design.usesOwnPhoto && model.photo == null
            holder.drawing?.cancel()
            holder.row.image.setImageDrawable(null)
            holder.row.addPhoto.isVisible = design.usesOwnPhoto
            holder.row.selected.isVisible = design == model.design
            holder.row.root.contentDescription =
                if (design.usesOwnPhoto) getString(R.string.your_photo) else design.id
            holder.row.root.setOnClickListener {
                // Tapping the photo tile again picks a different photo.
                if (pickFirst || (design.usesOwnPhoto && design == model.design)) {
                    pickPhoto.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                } else {
                    val before = items.indexOf(model.design)
                    model.choose(design)
                    notifyItemChanged(before)
                    notifyItemChanged(holder.bindingAdapterPosition)
                }
            }
            if (!pickFirst) holder.drawing = lifecycleScope.launch {
                holder.row.image.setImageBitmap(model.thumbnail(design))
            }
        }
    }

    private class Action(
        val label: CharSequence,
        val iconRes: Int = 0,
        val icon: android.graphics.drawable.Drawable? = null,
        val run: () -> Unit,
    )

    private class TargetAdapter(private val actions: List<Action>) :
        RecyclerView.Adapter<TargetAdapter.Holder>() {

        class Holder(val row: ItemShareTargetBinding) : RecyclerView.ViewHolder(row.root)

        override fun getItemCount() = actions.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemShareTargetBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val action = actions[position]
            with(holder.row) {
                label.text = action.label
                if (action.icon != null) {
                    icon.background = null
                    icon.setPadding(0, 0, 0, 0)
                    icon.clearColorFilter()
                    icon.setImageDrawable(action.icon)
                } else {
                    val pad = (14 * icon.resources.displayMetrics.density).toInt()
                    icon.setBackgroundResource(R.drawable.bg_pill)
                    icon.setPadding(pad, pad, pad, pad)
                    icon.setColorFilter(ContextCompat.getColor(icon.context, R.color.white))
                    icon.setImageResource(action.iconRes)
                }
                root.setOnClickListener { action.run() }
            }
        }
    }

    companion object {
        private const val EXTRA_QUOTE_ID = "quote_id"
        private const val EXTRA_FROM = "from"
        private const val EXTRA_WEEK = "week"

        fun intent(context: Context, quoteId: Long, from: String): Intent =
            Intent(context, ShareActivity::class.java)
                .putExtra(EXTRA_QUOTE_ID, quoteId)
                .putExtra(EXTRA_FROM, from)

        /**
         * For the notification and the widget. It opens in a task of its own (see the manifest), so
         * closing it goes back to the home screen, and it never shows the quote of an earlier tap.
         */
        fun outsideIntent(context: Context, quoteId: Long, from: String): Intent =
            intent(context, quoteId, from)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

        /** The recap of this week. */
        fun weekIntent(context: Context, from: String): Intent =
            Intent(context, ShareActivity::class.java)
                .putExtra(EXTRA_WEEK, true)
                .putExtra(EXTRA_FROM, from)
    }
}
