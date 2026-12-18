package com.example.motivational.qoutes.activities

import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.viewpager2.adapter.FragmentStateAdapter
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
import com.example.motivational.qoutes.utils.SystemBars
import com.example.motivational.qoutes.utils.UtilSharedPerefs
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FullViewActivity : AppCompatActivity(), InterfaceMisClick {
    private lateinit var binding: ActivityFullViewBinding
    private var cat = ""
    private var position = 0
    private lateinit var vMdl: QuotViewModel
    private var lstQuot = ArrayList<QuotModel?>()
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

        if (intent.getStringExtra("quote") != null) {
            val objQuote = Gson().fromJson(intent.getStringExtra("quote"), QuotModel::class.java)
            cat = objQuote.Category
            Log.d("logKeyQuote", objQuote.Quote)
            lstQuot.add(0, objQuote)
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
        binding.tvHeading.text = if (favourites) "Favourite" else cat.toUpperCase()
        lifecycleScope.launch {
            val quotes = if (favourites) vMdl.readAllFav() else readCategory()
            withContext(Dispatchers.Default) {
                lstQuot.addAll(quotes)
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
            }
            binding.quotesViewPager.adapter = QuotesPagerAdapter(this@FullViewActivity)
            binding.quotesViewPager.offscreenPageLimit = 1
            binding.quotesViewPager.currentItem = position
            myLoader?.dismiss()
            // Every category has quotes, so an empty one means the import failed.
            if (lstQuot.isEmpty() && !favourites) binding.emptyFlag.setText(R.string.quotes_unavailable)
            binding.emptyFlag.visibility = if (lstQuot.isEmpty()) View.VISIBLE else View.GONE
            binding.emptyLottie.visibility =
                if (lstQuot.isEmpty() && favourites) View.VISIBLE else View.GONE
        }

        // Back just closes the screen: no interstitial on Back or exit.
        binding.btnBack.setOnClickListener {
            finish()
        }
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

    private inner class QuotesPagerAdapter(fa: FragmentActivity) : FragmentStateAdapter(fa) {
        override fun getItemCount(): Int {
            return lstQuot.size

        }

        override fun createFragment(position: Int): Fragment {
            return FullScreenQuoteFragment.newInstance(lstQuot[position], position)
        }
    }

    override fun onMisTouch(model: QuotModel?): Boolean {
        return if (binding.quotesViewPager.currentItem == lstQuot.indexOf(model)) {
            false
        } else {
            binding.quotesViewPager.currentItem = lstQuot.indexOf(model)
            true
        }
    }

    override fun onWallChange(wall: Int) {
        binding.qoutWallpaper.setImageResource(UtilLists.wallpapers[wall])
    }

}
