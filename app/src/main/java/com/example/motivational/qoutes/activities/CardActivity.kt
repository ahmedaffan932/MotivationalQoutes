package com.example.motivational.qoutes.activities

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.MainThread
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.databinding.ActivityCardBinding
import com.example.motivational.qoutes.databinding.ItemCardBackgroundBinding
import com.example.motivational.qoutes.utils.GreetingCard
import com.example.motivational.qoutes.utils.ReviewPrompt
import com.example.motivational.qoutes.utils.Season
import com.example.motivational.qoutes.utils.ShareImage
import com.example.motivational.qoutes.utils.ShareTarget
import com.example.motivational.qoutes.utils.ShareText
import com.example.motivational.qoutes.utils.SystemBars
import com.example.motivational.qoutes.utils.UtilSharedPerefs
import com.google.android.material.imageview.ShapeableImageView
import com.google.firebase.analytics.ktx.analytics
import com.google.firebase.ktx.Firebase
import com.squareup.picasso.Picasso
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.math.roundToInt

class CardActivity : AppCompatActivity() {
    private lateinit var binding: ActivityCardBinding
    private lateinit var wish: String
    private var wall = 0
    private val group get() = intent.getStringExtra("group") ?: "none"
    private var imageJob: Job? = null
    private var requestingPermission = false
    private val requestWritePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        requestingPermission = false
        if (granted) {
            saveCard()
        } else if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O..Build.VERSION_CODES.P &&
            !shouldShowRequestPermissionRationale(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        ) {
            Toast.makeText(this, R.string.save_permission_off, Toast.LENGTH_LONG).show()
        } else {
            showToast(R.string.save_failed)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.edgeToEdge(this)
        val text = intent.getStringExtra("text")
        if (text.isNullOrBlank()) {
            finish()
            return
        }
        wish = text
        binding = ActivityCardBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBars.padToBars(binding.root, keyboard = true)
        binding.btnBack.setOnClickListener { finish() }
        binding.cardPreview.clipToOutline = true
        sizePreview()

        wall = Math.floorMod(savedInstanceState?.getInt("wall") ?: intent.getIntExtra("wall", 0), Season.backgrounds.size)
        binding.backgrounds.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.backgrounds.adapter = CardBackgroundAdapter(wall, ::showBackground)
        showBackground(wall)

        requestingPermission = savedInstanceState?.getBoolean("requestingPermission") == true
        if (savedInstanceState == null) {
            binding.fromInput.setText(UtilSharedPerefs.getCardFrom(this))
            Firebase.analytics.logEvent("card_open", bundleOf("group" to group))
        }
        binding.toInput.doAfterTextChanged { updatePreview() }
        binding.fromInput.doAfterTextChanged { updatePreview() }
        updatePreview()
        binding.btnCardShare.setOnClickListener { shareCard() }
        binding.btnCardSave.setOnClickListener { requestSave() }
        keepFocusedFieldInView()
    }

    /**
     * The keyboard shrinks the screen, but a scroll view does not move by itself when it shrinks: keep the
     * field being typed in, and the space under it, above the keyboard. Does nothing once it is in view.
     */
    private fun keepFocusedFieldInView() {
        val below = (56 * resources.displayMetrics.density).roundToInt()
        binding.root.viewTreeObserver.addOnGlobalLayoutListener {
            val field = currentFocus
            if (field === binding.toInput || field === binding.fromInput) {
                field.requestRectangleOnScreen(Rect(0, 0, field.width, field.height + below), false)
            }
        }
    }

    private fun sizePreview() {
        val preview = binding.cardPreview
        val root = binding.root
        if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            root.viewTreeObserver.addOnGlobalLayoutListener {
                // Exclude the system bars, but keep the card's size while the keyboard scrolls the fields.
                val bars = ViewCompat.getRootWindowInsets(root)?.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
                )
                val height = root.height - root.paddingTop - (bars?.bottom ?: 0) - binding.topBar.height
                val params = preview.layoutParams as ConstraintLayout.LayoutParams
                val availableWidth = root.width - root.paddingLeft - root.paddingRight - params.leftMargin - params.rightMargin
                val width = minOf(availableWidth, height * IMAGE_WIDTH / IMAGE_HEIGHT)
                if (width > 0 && params.width != width) {
                    preview.updateLayoutParams<ConstraintLayout.LayoutParams> { this.width = width }
                }
            }
        }
        val inset = resources.getDimensionPixelSize(R.dimen._18sdp)
        preview.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            // withMark uses output pixels scaled by device density. Reserve its bottom band in preview pixels.
            val markSpace = (40f * resources.displayMetrics.density * (bottom - top) / IMAGE_HEIGHT).roundToInt()
            val margin = maxOf(inset, markSpace)
            if ((binding.cardSignature.layoutParams as ConstraintLayout.LayoutParams).bottomMargin != margin) {
                binding.cardSignature.updateLayoutParams<ConstraintLayout.LayoutParams> { bottomMargin = margin }
                binding.cardBody.updateLayoutParams<ConstraintLayout.LayoutParams> { goneBottomMargin = margin }
            }
        }
    }

    private fun showBackground(index: Int) {
        wall = index
        binding.cardBackground.setImageResource(Season.background(index))
        binding.backgrounds.scrollToPosition(index)
    }

    private fun updatePreview() {
        val lines = GreetingCard.lines(binding.toInput.text?.toString(), wish, binding.fromInput.text?.toString(),
            { getString(R.string.card_dear, it) }, { getString(R.string.card_signed, it) })
        binding.cardGreeting.text = lines.greeting
        binding.cardGreeting.isVisible = lines.greeting != null
        binding.cardBody.text = lines.body
        binding.cardSignature.text = lines.signature
        binding.cardSignature.isVisible = lines.signature != null
    }

    override fun onResume() {
        super.onResume()
        ReviewPrompt.onReturn(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("wall", wall)
        outState.putBoolean("requestingPermission", requestingPermission)
    }

    @MainThread
    private fun render(): Bitmap {
        val preview = binding.cardPreview
        val bitmap = Bitmap.createBitmap(IMAGE_WIDTH, IMAGE_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(IMAGE_WIDTH.toFloat() / preview.width, IMAGE_HEIGHT.toFloat() / preview.height)
        // Drawn straight into the bitmap, the preview's rounded clip does not apply: the shared picture
        // fills its frame to the edges, as every other shared picture does.
        preview.draw(canvas)
        return bitmap
    }

    private fun withCard(event: String, export: suspend (Bitmap, onSuccess: () -> Unit) -> Unit) {
        if (imageJob?.isActive == true || requestingPermission) return
        imageJob = lifecycleScope.launch {
            binding.toInput.clearFocus()
            binding.fromInput.clearFocus()
            getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(binding.root.windowToken, 0)
            val preview = binding.cardPreview
            // A permission result can arrive before layout. Also let the latest edit finish its text layout.
            suspendCancellableCoroutine<Unit> { continuation ->
                val listener = preview.doOnPreDraw { continuation.resume(Unit) }
                continuation.invokeOnCancellation { listener.removeListener() }
                preview.invalidate()
            }
            if (!preview.isLaidOut || preview.width <= 0 || preview.height <= 0) return@launch
            val from = GreetingCard.cleanName(binding.fromInput.text?.toString())
            val params = bundleOf(
                "group" to group, "has_to" to if (binding.cardGreeting.isVisible) "yes" else "no",
                "has_from" to if (from != null) "yes" else "no"
            )
            val bitmap = render()
            val mark = getString(R.string.share_mark)
            val density = resources.displayMetrics.density
            val marked = withContext(Dispatchers.Default) { ShareImage.withMark(bitmap, mark, density) }
            val app = applicationContext
            export(marked) {
                UtilSharedPerefs.setCardFrom(app, from.orEmpty())
                Firebase.analytics.logEvent(event, params)
            }
        }
    }

    private fun shareCard() = withCard("card_share") { marked, onSuccess ->
        val caption = getString(R.string.share_caption_season, ShareText.link(packageName, ShareText.campaign(true)))
        try {
            val uri = ShareImage.write(applicationContext, marked)
            if (ShareImage.send(this, uri, caption, ShareTarget.MORE)) {
                ReviewPrompt.recordShare(applicationContext)
                onSuccess()
            }
        } catch (e: IOException) {
            Log.e("ShareImage", "Cannot write share image", e)
            showToast(R.string.share_failed)
        } catch (e: SecurityException) {
            Log.e("ShareImage", "Cannot share image", e)
            showToast(R.string.share_failed)
        }
    }

    private fun requestSave() {
        if (imageJob?.isActive == true || requestingPermission) return
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED
        ) {
            requestingPermission = true
            requestWritePermission.launch(permission)
        } else {
            saveCard()
        }
    }

    private fun saveCard() = withCard("card_save") { marked, onSuccess ->
        val app = applicationContext
        val saved = withContext(Dispatchers.IO) {
            val success = ShareImage.saveToGallery(app, marked, "card_${System.currentTimeMillis()}.jpg")
            if (success) onSuccess()
            success
        }
        showToast(if (saved) R.string.saved else R.string.save_failed)
    }

    private fun showToast(@StringRes message: Int) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val IMAGE_WIDTH = 1080
        private const val IMAGE_HEIGHT = 1350

        fun intent(context: Context, text: String, wall: Int, group: String) =
            Intent(context, CardActivity::class.java).apply {
                putExtra("text", text)
                putExtra("wall", wall)
                putExtra("group", group)
            }
    }
}

private class CardBackgroundAdapter(private var selected: Int, private val onPick: (Int) -> Unit) :
    RecyclerView.Adapter<CardBackgroundAdapter.Holder>() {

    class Holder(val image: ShapeableImageView) : RecyclerView.ViewHolder(image)

    override fun getItemCount() = Season.backgrounds.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val image = ItemCardBackgroundBinding.inflate(LayoutInflater.from(parent.context), parent, false).root
        image.shapeAppearanceModel = image.shapeAppearanceModel.withCornerSize(8f * image.resources.displayMetrics.density)
        return Holder(image)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val image = holder.image
        Picasso.get().load(Season.background(position)).fit().centerCrop().into(image)
        image.contentDescription = image.context.getString(R.string.card_background, position + 1)
        image.isSelected = position == selected
        image.strokeWidth = if (image.isSelected) 2f * image.resources.displayMetrics.density else 0f
        image.setOnClickListener {
            val previous = selected
            selected = position
            if (previous != selected) {
                notifyItemChanged(previous)
                notifyItemChanged(selected)
            }
            onPick(position)
        }
    }
}
