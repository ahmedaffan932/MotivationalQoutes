package com.example.motivational.qoutes.activities

import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.ads.*
import com.example.motivational.qoutes.database.QuotModel
import com.example.motivational.qoutes.database.QuotViewModel
import com.example.motivational.qoutes.database.QuoteImport
import com.example.motivational.qoutes.database.SEASON_CATEGORY
import com.example.motivational.qoutes.databinding.ActivityFullViewBinding
import com.example.motivational.qoutes.fragments.FullScreenQuoteFragment
import com.example.motivational.qoutes.interfaces.InterfaceMisClick
import com.example.motivational.qoutes.utils.CustomDialog
import com.example.motivational.qoutes.utils.UtilLists
import com.example.motivational.qoutes.utils.Misc
import com.example.motivational.qoutes.utils.ReviewPrompt
import com.example.motivational.qoutes.utils.Season
import com.example.motivational.qoutes.utils.SystemBars
import com.example.motivational.qoutes.utils.UtilSharedPerefs
import com.google.gson.Gson
import com.google.firebase.analytics.ktx.analytics
import com.google.firebase.ktx.Firebase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun pageId(row: QuotModel?, position: Int): Long = row?.id?.toLong() ?: (Long.MIN_VALUE + position)

class FullViewActivity : AppCompatActivity(), InterfaceMisClick {
    private lateinit var binding: ActivityFullViewBinding
    private var cat = ""
    private var position = 0
    private lateinit var vMdl: QuotViewModel
    private var lstQuot: List<QuotModel?> = emptyList()
    private var seasonRows: List<QuotModel> = emptyList()
    private var selectedGroup: String? = null
    private val seasonPageChange = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageSelected(position: Int) = showSeasonBackground(position)
    }
    private var myLoader: CustomDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.edgeToEdge(this)
        binding = ActivityFullViewBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // The screen is drawn under the system bars: keep the back arrow below the status bar, and
        // the quote's buttons and the share sheet above the navigation bar.
        SystemBars.padToBars(binding.root)

        vMdl = QuotViewModel(application)
        cat = intent.getStringExtra("cat") ?: ""
        position = intent.getIntExtra("pos", 0)

        val openingQuote = intent.getStringExtra("quote")?.let { Gson().fromJson(it, QuotModel::class.java) }
        if (openingQuote != null) {
            cat = openingQuote.Category
            if (savedInstanceState == null) Firebase.analytics.logEvent("UserFromNotification", null)
            Log.d("logKeyQuote", openingQuote.Quote)
        }


        myLoader = Misc.showProgressD(this@FullViewActivity)
        if (UtilSharedPerefs.getIsGuideAllowedToShow(this@FullViewActivity)) {
            Misc.showGuide(
                this@FullViewActivity,
                "handClick.json",
                resources.getString(R.string.handClickString)
            ).setOnDismissListener {
                Misc.showGuide(
                    this@FullViewActivity,
                    "slide.json",
                    resources.getString(R.string.slideString)
                )
            }
            UtilSharedPerefs.setIsGuideAllowedToShow(this@FullViewActivity, false)
        }

        // After a failed import this tries again; otherwise it does nothing.
        QuoteImport.start(this)
        val favourites = cat == "MFAV"
        val seasonMode = cat == SEASON_CATEGORY
        binding.tvHeading.text = when {
            seasonMode -> getString(R.string.ny_heading)
            favourites -> "Favourite"
            else -> cat.toUpperCase()
        }
        if (seasonMode || favourites) {
            // A wish brings its own background: let the page, and the screen's wallpaper behind ordinary
            // pages, run to the bottom edge, so no strip shows under a wish. (The banner container below
            // is never filled.)
            for (view in listOf(binding.quotesViewPager, binding.qoutWallpaper)) {
                (view.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin = 0
                view.requestLayout()
            }
        }
        // The background the user chose last, which is also the one a shared picture gets.
        if (!seasonMode) binding.qoutWallpaper.setImageResource(UtilLists.wallpapers[Misc.wallpaperInt])
        if (seasonMode) {
            val tag = (savedInstanceState ?: intent.extras)?.getString("group")
            selectedGroup = Season.groups.firstOrNull { it.tag == tag }?.tag
            binding.quotesViewPager.registerOnPageChangeCallback(seasonPageChange)
        }
        lifecycleScope.launch {
            val quotes = if (favourites) vMdl.readAllFav() else readCategory()
            val rows = if (openingQuote == null) quotes else {
                val first = quotes.firstOrNull { it.id == openingQuote.id } ?: openingQuote
                listOf(first) + quotes.filter { it.id != openingQuote.id }
            }
            binding.quotesViewPager.offscreenPageLimit = 1
            if (seasonMode) {
                seasonRows = if (openingQuote == null) rows else rows.distinctBy { it.id }
                savedInstanceState?.getBundle("walls")?.let { walls ->
                    for (row in seasonRows) row.wall = walls.getInt(row.id.toString(), row.wall)
                }
                binding.seasonGroupsScroll.visibility = View.VISIBLE
                binding.seasonTopShade.visibility = View.VISIBLE
                Season.fillGroups(binding.seasonGroups, Season.groups, selectedGroup) { tag ->
                    selectedGroup = tag
                    Season.selectGroup(binding.seasonGroups, tag)
                    showSeasonGroup(0)
                    Firebase.analytics.logEvent("ny_open", bundleOf("group" to (tag ?: "all"), "from" to "screen"))
                }
                showSeasonGroup(savedInstanceState?.getInt("page", position) ?: position)
            } else {
                lstQuot = withContext(Dispatchers.Default) { pagerRows(rows) }
                showPages(savedInstanceState?.getInt("page", position) ?: position)
            }
            myLoader?.dismiss()
        }

        // Back just closes the screen: no interstitial on Back or exit.
        binding.btnBack.setOnClickListener {
            finish()
        }
    }

    private fun showSeasonGroup(page: Int) {
        lstQuot = pagerRows(Season.filter(seasonRows, selectedGroup))
        showPages(page)
        showSeasonBackground(binding.quotesViewPager.currentItem)
    }

    private fun showPages(page: Int) {
        binding.quotesViewPager.adapter = QuotesPagerAdapter(this, lstQuot)
        if (cat == SEASON_CATEGORY) binding.quotesViewPager.setCurrentItem(page, false)
        else binding.quotesViewPager.currentItem = page
        val favourites = cat == "MFAV"
        if (lstQuot.isEmpty() && !favourites) {
            binding.emptyFlag.setText(if (seasonRows.isEmpty()) R.string.quotes_unavailable else R.string.ny_empty_group)
        }
        binding.emptyFlag.visibility = if (lstQuot.isEmpty()) View.VISIBLE else View.GONE
        binding.emptyLottie.visibility = if (lstQuot.isEmpty() && favourites) View.VISIBLE else View.GONE
    }

    private fun pagerRows(quotes: List<QuotModel>): List<QuotModel?> {
        val lstQuot = ArrayList<QuotModel?>(quotes)
        //adding ads in list
        if (Ads.inBetweenQuotesNativeAdPosition > 1) {
            for (i in 0 until lstQuot.size) {
                if (i >= Ads.inBetweenQuotesNativeAdStartingIndex) {
                    if (i % Ads.inBetweenQuotesNativeAdPosition == 0) {
                        lstQuot.add(i, null)
                    }
                }
            }
        }
        return lstQuot
    }

    private fun showSeasonBackground(position: Int) {
        lstQuot.getOrNull(position)?.let { binding.qoutWallpaper.setImageResource(Season.background(it.wall)) }
    }

    // Restored fragments can hold a parcelled copy. Use the loaded row so edits survive refiltering.
    // In Favourites a saved wish keeps its own background too; there its page holds the row.
    internal fun seasonWish(model: QuotModel): QuotModel? = when (cat) {
        SEASON_CATEGORY -> seasonRows.firstOrNull { it.id == model.id } ?: model
        "MFAV" -> model
        else -> null
    }

    // The screen's copy of a wish's background only avoids a flash behind its page.
    internal fun onWishWallChange(wall: Int) {
        if (cat == SEASON_CATEGORY) binding.qoutWallpaper.setImageResource(Season.background(wall))
    }

    private suspend fun readCategory(): List<QuotModel> {
        val emptyText = binding.emptyFlag.text
        val quotes = QuoteImport.state.flowWithLifecycle(lifecycle).mapNotNull { state ->
            val rows = vMdl.readByCat(cat)
            val waitingForSeed = cat == SEASON_CATEGORY && !state.seedReady
            val waiting = rows.isEmpty() && !state.failed && (!state.mainReady || waitingForSeed)
            if (waiting) {
                myLoader?.dismiss()
                binding.emptyFlag.setText(R.string.loading_quotes)
                binding.emptyFlag.visibility = View.VISIBLE
                null
            } else rows
        }.first()
        binding.emptyFlag.text = emptyText
        return quotes
    }

    private inner class QuotesPagerAdapter(
        fa: FragmentActivity, private val pages: List<QuotModel?>
    ) : FragmentStateAdapter(fa) {
        override fun getItemCount() = pages.size

        override fun getItemId(position: Int): Long = pageId(pages[position], position)

        override fun containsItem(itemId: Long): Boolean = pages.indices.any { getItemId(it) == itemId }

        override fun createFragment(position: Int): Fragment {
            return FullScreenQuoteFragment.newInstance(pages[position], position)
        }
    }

    override fun onMisTouch(model: QuotModel?): Boolean {
        // By id: a page restored after a rotation holds its own copy of the row.
        val index = if (model != null) lstQuot.indexOfFirst { it?.id == model.id } else lstQuot.indexOf(model)
        return if (binding.quotesViewPager.currentItem == index) {
            false
        } else {
            binding.quotesViewPager.currentItem = index
            true
        }
    }

    override fun onWallChange(wall: Int) {
        binding.qoutWallpaper.setImageResource(UtilLists.wallpapers[wall])
    }

    override fun onResume() {
        super.onResume()
        ReviewPrompt.onReturn(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("page", binding.quotesViewPager.currentItem)
        if (cat == SEASON_CATEGORY) {
            outState.putString("group", selectedGroup)
            outState.putBundle("walls", Bundle().apply {
                for (row in seasonRows) putInt(row.id.toString(), row.wall)
            })
        }
    }

    override fun onDestroy() {
        if (cat == SEASON_CATEGORY) binding.quotesViewPager.unregisterOnPageChangeCallback(seasonPageChange)
        super.onDestroy()
    }

}
