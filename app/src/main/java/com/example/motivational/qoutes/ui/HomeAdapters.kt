package com.example.motivational.qoutes.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.motivational.qoutes.data.Topic
import com.example.motivational.qoutes.data.Topics
import com.example.motivational.qoutes.data.WeekTheme
import com.example.motivational.qoutes.databinding.ItemTopicBinding
import com.example.motivational.qoutes.databinding.ItemTopicsHeaderBinding
import java.time.LocalDate

/** Above the topics: the search box and the theme of the week. */
class TopicsHeaderAdapter(
    private val onSearch: () -> Unit,
    private val onWeek: () -> Unit,
) : RecyclerView.Adapter<TopicsHeaderAdapter.Holder>() {

    class Holder(val binding: ItemTopicsHeaderBinding) : RecyclerView.ViewHolder(binding.root)

    override fun getItemCount() = 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemTopicsHeaderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        binding.searchBox.setOnClickListener { onSearch() }
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val theme = Topics.find(WeekTheme.slugFor(LocalDate.now())) ?: return
        with(holder.binding) {
            weekImage.setImageResource(theme.image)
            weekTitle.setText(theme.title)
            week.setOnClickListener { onWeek() }
        }
    }
}

class TopicAdapter(
    private val topics: List<Topic>,
    private val onClick: (Topic) -> Unit,
) : RecyclerView.Adapter<TopicAdapter.Holder>() {

    class Holder(val binding: ItemTopicBinding) : RecyclerView.ViewHolder(binding.root)

    override fun getItemCount() = topics.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemTopicBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val topic = topics[position]
        with(holder.binding) {
            image.setImageResource(topic.image)
            title.setText(topic.title)
            root.setOnClickListener { onClick(topic) }
        }
    }
}
