package com.example.motivational.qoutes.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.motivational.qoutes.databinding.ItemOnboardingPageBinding
import com.example.motivational.qoutes.utils.OnboardingPage
import com.example.motivational.qoutes.utils.SystemBars

internal class OnboardingPagerAdapter(
    private val pages: List<OnboardingPage>
) : RecyclerView.Adapter<OnboardingPagerAdapter.PageHolder>() {
    private val attached = mutableSetOf<PageHolder>()
    private var selected = RecyclerView.NO_POSITION
    private var activityResumed = false

    fun selectPage(position: Int) {
        selected = position
        attached.forEach(::updatePlayback)
    }

    fun setResumed(value: Boolean) {
        activityResumed = value
        attached.forEach(::updatePlayback)
    }

    private fun updatePlayback(holder: PageHolder) {
        holder.setPlaying(activityResumed && holder.layoutPosition == selected)
    }

    override fun getItemCount() = pages.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageHolder {
        val binding = ItemOnboardingPageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return PageHolder(binding)
    }

    override fun onBindViewHolder(holder: PageHolder, position: Int) {
        holder.bind(pages[position])
        if (holder in attached) updatePlayback(holder)
    }

    override fun onViewAttachedToWindow(holder: PageHolder) {
        attached.add(holder)
        ViewCompat.requestApplyInsets(holder.itemView)
        updatePlayback(holder)
    }

    override fun onViewDetachedFromWindow(holder: PageHolder) {
        attached.remove(holder)
        holder.setPlaying(false)
    }

    override fun onViewRecycled(holder: PageHolder) {
        attached.remove(holder)
        holder.recycle()
    }

    class PageHolder(private val binding: ItemOnboardingPageBinding) : RecyclerView.ViewHolder(binding.root) {
        private var backgrounds = intArrayOf()
        private var index = 0
        private var playing = false
        private val advance = Runnable { nextBackground() }

        init {
            SystemBars.padToBars(binding.pageContent)
            ViewCompat.setAccessibilityHeading(binding.pageTitle, true)
        }

        fun bind(page: OnboardingPage) {
            setPlaying(false)
            backgrounds = page.backgrounds
            index = 0
            binding.pageBackground.setImageResource(backgrounds[index])
            binding.pageTitle.setText(page.title)
            binding.pageBody.setText(page.body)
            binding.pageSample.setText(page.sample)
            binding.pageScroll.scrollTo(0, 0)

            val click = if (backgrounds.size > 1) View.OnClickListener { nextBackground() } else null
            // The scrollable text handles taps inside it. The root handles the surrounding photo.
            for (view in listOf(itemView, binding.pageText)) {
                view.setOnClickListener(click)
                view.isClickable = click != null
            }
        }

        fun setPlaying(selectedAndResumed: Boolean) {
            val play = selectedAndResumed && backgrounds.size > 1
            if (playing == play) return
            playing = play
            if (play) {
                itemView.postDelayed(advance, 1400L)
            } else {
                itemView.removeCallbacks(advance)
                binding.pageBackgroundNext.animate().cancel()
                commitFade()
            }
        }

        private fun nextBackground() {
            if (!playing) return
            itemView.removeCallbacks(advance)
            val next = binding.pageBackgroundNext
            next.animate().cancel()
            commitFade()
            index = (index + 1) % backgrounds.size
            next.setImageResource(backgrounds[index])
            next.animate().alpha(1f).setDuration(300L).withEndAction { commitFade() }.start()
            itemView.postDelayed(advance, 1400L)
        }

        private fun commitFade() {
            val next = binding.pageBackgroundNext
            val picture = next.drawable ?: return
            next.setImageDrawable(null)
            next.alpha = 0f
            binding.pageBackground.setImageDrawable(picture)
        }

        fun recycle() {
            setPlaying(false)
            binding.pageBackground.setImageDrawable(null)
        }
    }
}
