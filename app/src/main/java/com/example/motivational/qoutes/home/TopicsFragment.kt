package com.example.motivational.qoutes.home

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import com.example.motivational.qoutes.activities.FullViewActivity
import com.example.motivational.qoutes.activities.SearchActivity
import com.example.motivational.qoutes.data.Topics
import com.example.motivational.qoutes.databinding.FragmentTopicsBinding
import com.example.motivational.qoutes.reader.FeedRequest
import com.example.motivational.qoutes.reader.ReaderFragment
import com.example.motivational.qoutes.ui.TopicAdapter
import com.example.motivational.qoutes.ui.TopicsHeaderAdapter
import com.example.motivational.qoutes.ui.padForBars

/** Search and every topic. */
class TopicsFragment : Fragment() {

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val binding = FragmentTopicsBinding.inflate(inflater, container, false)
        binding.toolbar.padForBars(top = true)
        binding.btnMenu.setOnClickListener { (activity as? ReaderFragment.Host)?.openMenu() }

        val columns = (resources.configuration.screenWidthDp / TOPIC_WIDTH_DP).coerceIn(2, 6)
        binding.topicList.layoutManager = GridLayoutManager(requireContext(), columns).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int) = if (position == 0) columns else 1
            }
        }
        binding.topicList.adapter = ConcatAdapter(
            TopicsHeaderAdapter(
                onSearch = { startActivity(Intent(requireContext(), SearchActivity::class.java)) },
                onWeek = {
                    startActivity(FullViewActivity.intent(requireContext(), FeedRequest(FeedRequest.Kind.WEEK)))
                },
            ),
            TopicAdapter(Topics.all) {
                startActivity(
                    FullViewActivity.intent(requireContext(), FeedRequest(FeedRequest.Kind.TOPIC, it.slug))
                )
            },
        )
        return binding.root
    }

    private companion object {
        const val TOPIC_WIDTH_DP = 190
    }
}
