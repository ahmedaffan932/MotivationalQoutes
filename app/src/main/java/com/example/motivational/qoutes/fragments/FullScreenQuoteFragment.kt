package com.example.motivational.qoutes.fragments

import android.Manifest
import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.os.bundleOf
import androidx.core.view.doOnPreDraw
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.activities.CardActivity
import com.example.motivational.qoutes.activities.FullViewActivity
import com.example.motivational.qoutes.database.AppDatabase
import com.example.motivational.qoutes.database.QuotModel
import com.example.motivational.qoutes.database.QuotRepository
import com.example.motivational.qoutes.databinding.FragmentFullScreenQuoteBinding
import com.example.motivational.qoutes.interfaces.InterfaceMisClick
import com.example.motivational.qoutes.utils.*
import com.example.motivational.qoutes.utils.Misc.wallpaperInt
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.shape.ShapeAppearanceModel
import com.google.firebase.analytics.ktx.analytics
import com.google.firebase.ktx.Firebase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume

private const val ARG_PARAM1 = "param1"
private const val ARG_PARAM2 = "param2"

class FullScreenQuoteFragment : Fragment() {
    private lateinit var binding: FragmentFullScreenQuoteBinding
    private var param1: QuotModel? = null
    private var param2: Int? = null
    private val seasonQuote: QuotModel?
        get() = param1?.takeIf(Season::isSeasonal)?.let { (activity as? FullViewActivity)?.seasonWish(it) }
    // A wish or classic quote keeps its author line wherever it is shown, Favourites included.
    private val cardText: String?
        get() = (seasonQuote ?: param1)?.let { if (Season.isSeasonal(it)) Season.cardText(it) else it.Quote }
    private lateinit var repository: QuotRepository
    private lateinit var infc: InterfaceMisClick
    private var imageJob: Job? = null
    private var favouriteWriteRunning = false
    private val cardTapGuard = TapGuard()
    private var wallpaperDialog: CustomDialog? = null
    private val requestWritePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (param1 != null && view != null) {
            if (granted) {
                saveQuote()
            } else if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O..Build.VERSION_CODES.P &&
                !shouldShowRequestPermissionRationale(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            ) {
                showToast(R.string.save_permission_off, Toast.LENGTH_LONG)
            } else {
                showToast(R.string.save_failed)
            }
        }
    }
    private val speech = lazy {
        // Pass in context and the listener.
        TextToSpeech(requireContext(),
            TextToSpeech.OnInitListener { status ->
                // set our locale only if init was success.
                if (status == TextToSpeech.SUCCESS) {
                    textToSpeechEngine.language = Locale.ENGLISH
                }
            })
    }
    private val textToSpeechEngine: TextToSpeech by speech


    override fun onPause() {
        Log.d("logkey", "onPause: ${param1?.Popularity}")
        binding.constraintLayoutOptions.visibility = View.GONE
        binding.btnAddNames.visibility = View.GONE
        binding.btnFullScreenClose.visibility = View.GONE
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            param1 = it.getParcelable(ARG_PARAM1)
            param2 = it.getInt(ARG_PARAM2)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        binding = FragmentFullScreenQuoteBinding.inflate(inflater, container, false)
        textToSpeechEngine.speak("", TextToSpeech.QUEUE_FLUSH, null, "tts1")
        BottomSheetBehavior.from(binding.bottomSheetQualities.frameLayout).apply {
            // The closed sheet takes no space. Without this, Android 15+ (which draws the app
            // under the navigation bar) raises the peek to the gesture area plus 48dp, and the
            // sheet then covers the Share/Fav/Speak/Copy row and takes its taps.
            isGestureInsetBottomIgnored = true
            peekHeight = 0
            this.state = BottomSheetBehavior.STATE_COLLAPSED
        }


        BottomSheetBehavior.from(binding.bottomSheetQualities.frameLayout)
            .addBottomSheetCallback(object :
                BottomSheetBehavior.BottomSheetCallback() {
                override fun onStateChanged(bottomSheet: View, newState: Int) {
//                    if (newState == BottomSheetBehavior.STATE_EXPANDED) {
//                        binding.quotLayout.qoutWallpaper.visibility = View.VISIBLE
//                    } else {
//                        binding.quotLayout.qoutWallpaper.visibility = View.GONE
//                    }
                }

                override fun onSlide(bottomSheet: View, slideOffset: Float) {
                }

            })
        repository = QuotRepository(AppDatabase.getInstance(requireContext().applicationContext).userDao())
        infc = activity as InterfaceMisClick

        binding.mView.visibility = View.VISIBLE
        binding.adFrameLayout.visibility = View.GONE
        binding.quotLayout.qoutData.text = cardText
        if (param1 == null) {
            binding.quotLayout.qoutData.setText(R.string.filler_quote)
        }
        val wish = seasonQuote
        if (wish != null) {
            // Each wish has its own background, so it stays in the page and moves with the swipe.
            binding.quotLayout.qoutWallpaper.visibility = View.VISIBLE
            // Square corners: a shared wish fills its picture to the edges.
            binding.quotLayout.qoutWallpaper.shapeAppearanceModel = ShapeAppearanceModel()
            binding.quotLayout.qoutWallpaper.setImageResource(Season.background(wish.wall))
            binding.seasonBottomShade.visibility = View.VISIBLE
        } else {
            binding.quotLayout.qoutWallpaper.setImageResource(UtilLists.wallpapers[wallpaperInt])
        }

        updateUi()
        if (param1 == null) return binding.root
        btnClicks()

        binding.root.setOnClickListener {
            if (!infc.onMisTouch(param1)) {
                val currentWish = seasonQuote
                if (BottomSheetBehavior.from(binding.bottomSheetQualities.frameLayout).state == BottomSheetBehavior.STATE_EXPANDED) {
                    BottomSheetBehavior.from(binding.bottomSheetQualities.frameLayout).state =
                        BottomSheetBehavior.STATE_COLLAPSED
                } else if (currentWish != null) {
                    currentWish.wall = Season.nextBackground(currentWish.wall)
                    binding.quotLayout.qoutWallpaper.setImageResource(Season.background(currentWish.wall))
                    (activity as? FullViewActivity)?.onWishWallChange(currentWish.wall)
                } else {
                    wallpaperInt = Misc.getNextWallpaper(wallpaperInt)
                    binding.quotLayout.qoutWallpaper.setImageResource(UtilLists.wallpapers[wallpaperInt])
                    binding.quotLayout.qoutWallpaper.destroyDrawingCache()
                    infc.onWallChange(wallpaperInt)
                }

            }
        }
        binding.root.setOnLongClickListener {
            if (!infc.onMisTouch(param1)) {
                Misc.copyToClip(requireContext(), cardText ?: "")
                Misc.showSnackBar(binding.constraintLayoutOptions, getString(R.string.quote_copied))
            }
            return@setOnLongClickListener true
        }
        return binding.root
    }

    private fun btnClicks() {
        val options = binding.bottomSheetQualities
        val sheet = BottomSheetBehavior.from(options.frameLayout)
        binding.btnAddNames.setOnClickListener {
            val wish = seasonQuote ?: return@setOnClickListener
            val text = cardText ?: return@setOnClickListener
            if (cardTapGuard.tryEnter()) {
                startActivity(CardActivity.intent(requireContext(), text, wish.wall, wish.Tags.firstOrNull() ?: "none"))
            }
        }
        binding.btnFullScreenClose.setOnClickListener {
        }
        binding.btnSpk.setOnClickListener {
            textToSpeechEngine.speak(cardText, TextToSpeech.QUEUE_FLUSH, null, "tts1")
        }
        binding.btnFav.setOnClickListener {
            if (favouriteWriteRunning) return@setOnClickListener
            // A filler page has no quote to save; updateQoute(null) crashed the app.
            val quote = seasonQuote ?: param1 ?: return@setOnClickListener
            favouriteWriteRunning = true
            quote.isFav = if (quote.isFav == 1) 0 else 1
            updateUi()
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    withContext(Dispatchers.IO + NonCancellable) { repository.updateQoute(quote) }
                } finally {
                    favouriteWriteRunning = false
                }
            }
        }
        binding.btnCopy.setOnClickListener {
            Misc.copyToClip(requireContext(), cardText ?: "")
            Misc.showSnackBar(binding.constraintLayoutOptions, getString(R.string.quote_copied))
        }
        binding.btnShare.setOnClickListener { sheet.state = BottomSheetBehavior.STATE_EXPANDED }
        options.btnClose.setOnClickListener { sheet.state = BottomSheetBehavior.STATE_COLLAPSED }
        options.btnPlaySound.setOnClickListener {
            sheet.state = BottomSheetBehavior.STATE_COLLAPSED
            textToSpeechEngine.speak(cardText, TextToSpeech.QUEUE_FLUSH, null, "tts1")
        }
        options.btnMoreOpts.setOnClickListener {
            sheet.state = BottomSheetBehavior.STATE_COLLAPSED
            share(ShareTarget.MORE)
        }
        options.btnRed.setOnClickListener { share(ShareTarget.INSTAGRAM) }
        options.btnBlack.setOnClickListener { share(ShareTarget.TIKTOK) }
        options.btnBlue.setOnClickListener { share(ShareTarget.FACEBOOK) }
        options.btnGreen.setOnClickListener { share(ShareTarget.WHATSAPP) }
        options.btnSparrow.setOnClickListener { share(ShareTarget.X) }
        options.btnSetWallpaper.setOnClickListener {
            sheet.state = BottomSheetBehavior.STATE_COLLAPSED
            setWallpaper()
        }
        options.btnDownload.setOnClickListener {
            sheet.state = BottomSheetBehavior.STATE_COLLAPSED
            val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(requireContext(), permission) != PackageManager.PERMISSION_GRANTED
            ) {
                requestWritePermission.launch(permission)
            } else {
                saveQuote()
            }
        }
    }

    private fun withCard(action: suspend (Bitmap) -> Unit) {
        if (param1 == null || imageJob?.isActive == true) return
        imageJob = viewLifecycleOwner.lifecycleScope.launch {
            val card = binding.quotLayout.root
            val wallpaper = binding.quotLayout.qoutWallpaper
            val hiddenWallpaper = if (seasonQuote == null) View.GONE else View.VISIBLE
            // A page made before the user changed the background still holds the earlier one: draw the
            // one that is on screen now.
            if (seasonQuote == null) wallpaper.setImageResource(UtilLists.wallpapers[wallpaperInt])
            wallpaper.visibility = View.VISIBLE
            val bitmap = try {
                if (hiddenWallpaper == View.GONE || !card.isLaidOut) {
                    suspendCancellableCoroutine<Unit> { continuation ->
                        val listener = wallpaper.doOnPreDraw { continuation.resume(Unit) }
                        continuation.invokeOnCancellation { listener.removeListener() }
                    }
                }
                ShareImage.capture(card)
            } finally {
                wallpaper.visibility = hiddenWallpaper
            }
            action(bitmap)
        }
    }

    private suspend fun marked(bitmap: Bitmap): Bitmap {
        val name = getString(R.string.share_mark)
        val density = resources.displayMetrics.density
        return withContext(Dispatchers.Default) { ShareImage.withMark(bitmap, name, density) }
    }

    private fun share(target: ShareTarget) = withCard { bitmap ->
        val app = requireContext().applicationContext
        val seasonal = Season.isSeasonal(param1)
        val caption = getString(
            if (seasonal) R.string.share_caption_season else R.string.share_caption,
            ShareText.link(app.packageName, ShareText.campaign(seasonal))
        )
        try {
            val uri = ShareImage.write(app, marked(bitmap))
            val host = activity ?: return@withCard
            if (ShareImage.send(host, uri, caption, target)) {
                ReviewPrompt.recordShare(app)
                logShare(target.key, shareSeason)
            }
        } catch (e: IOException) {
            Log.e("ShareImage", "Cannot write share image", e)
            showToast(R.string.share_failed)
        } catch (e: SecurityException) {
            Log.e("ShareImage", "Cannot share image", e)
            showToast(R.string.share_failed)
        }
    }

    private fun saveQuote() = withCard { bitmap ->
        val app = requireContext().applicationContext
        val season = shareSeason
        val image = marked(bitmap)
        val saved = withContext(Dispatchers.IO) {
            val success = ShareImage.saveToGallery(app, image, "quote_${System.currentTimeMillis()}.jpg")
            if (success) logShare("download", season)
            success
        }
        showToast(if (saved) R.string.saved else R.string.save_failed)
    }

    private fun setWallpaper() = withCard { bitmap ->
        if (!isAdded) return@withCard
        val app = requireContext().applicationContext
        val season = shareSeason
        wallpaperDialog = Misc.showProgressD(requireContext())
        try {
            withContext(Dispatchers.IO) {
                WallpaperManager.getInstance(app).setBitmap(bitmap)
                logShare("wallpaper", season)
            }
            showToast(R.string.wallpaper_updated)
        } catch (e: IOException) {
            Log.e("ShareImage", "Cannot set wallpaper", e)
            showToast(R.string.wallpaper_failed)
        } catch (e: SecurityException) {
            Log.e("ShareImage", "Wallpaper access denied", e)
            showToast(R.string.wallpaper_failed)
        } finally {
            if (isAdded) dismissWallpaperDialog()
        }
    }

    private val shareSeason: String
        get() = seasonQuote?.Tags?.firstOrNull() ?: "none"

    private fun logShare(target: String, season: String) {
        Firebase.analytics.logEvent("quote_share", bundleOf(
            "target" to target, "season" to season
        ))
    }

    private fun showToast(@StringRes message: Int, duration: Int = Toast.LENGTH_SHORT) {
        if (isAdded) Toast.makeText(requireContext(), message, duration).show()
    }

    private fun dismissWallpaperDialog() {
        wallpaperDialog?.dismiss()
        wallpaperDialog = null
    }

    override fun onDestroyView() {
        dismissWallpaperDialog()
        super.onDestroyView()
    }

    override fun onDestroy() {
        // Every page opens its own speech engine: close it with the page, or its connection leaks.
        if (speech.isInitialized()) {
            textToSpeechEngine.stop()
            textToSpeechEngine.shutdown()
        }
        super.onDestroy()
    }


    private fun updateUi() {
        binding.constraintLayoutOptions.visibility = View.VISIBLE
        binding.btnAddNames.visibility = if (seasonQuote != null) View.VISIBLE else View.GONE
//        binding.btnFullScreenClose.visibility = View.VISIBLE
        if ((seasonQuote ?: param1)?.isFav == 1) {
            binding.btnFav.setImageDrawable(
                ResourcesCompat.getDrawable(
                    requireActivity().resources,
                    R.drawable.ic_my_fav,
                    requireContext().theme
                )
            )
            binding.btnFav.imageTintList = ColorStateList.valueOf(
                ResourcesCompat.getColor(
                    resources,
                    R.color.clr_blue,
                    requireContext().theme
                )
            )
        } else {
            binding.btnFav.setImageDrawable(
                ResourcesCompat.getDrawable(
                    requireActivity().resources,
                    R.drawable.ic_fav,
                    requireContext().theme
                )
            )
            binding.btnFav.imageTintList = ColorStateList.valueOf(
                ResourcesCompat.getColor(
                    resources,
                    R.color.white,
                    requireContext().theme
                )
            )
        }
    }

    override fun onResume() {
        super.onResume()
        cardTapGuard.reset()
        seasonQuote?.let { binding.quotLayout.qoutWallpaper.setImageResource(Season.background(it.wall)) }
        updateUi()
    }

    companion object {
        @JvmStatic
        fun newInstance(param1: QuotModel?, position: Int) =
            FullScreenQuoteFragment().apply {
                arguments = Bundle().apply {
                    putParcelable(ARG_PARAM1, param1)
                    putInt(ARG_PARAM2, position)
                }
            }
    }
}
