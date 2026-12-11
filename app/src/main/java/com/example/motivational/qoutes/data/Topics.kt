package com.example.motivational.qoutes.data

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.motivational.qoutes.R

/** A browsable subject. [slug] matches the topics column that build_quotes.py writes. */
data class Topic(val slug: String, @StringRes val title: Int, @DrawableRes val image: Int)

object Topics {
    val all: List<Topic> = listOf(
        Topic("motivation", R.string.topic_motivation, R.drawable.cat24),
        Topic("success", R.string.topic_success, R.drawable.cat20),
        Topic("inspiration", R.string.topic_inspiration, R.drawable.cat4),
        Topic("life", R.string.topic_life, R.drawable.cat0),
        Topic("happiness", R.string.topic_happiness, R.drawable.cat1),
        Topic("love", R.string.topic_love, R.drawable.cat2),
        Topic("positive", R.string.topic_positive, R.drawable.cat30),
        Topic("hope", R.string.topic_hope, R.drawable.cat14),
        Topic("affirmations", R.string.topic_affirmations, R.drawable.rp34),
        Topic("courage", R.string.topic_courage, R.drawable.rp1),
        Topic("strength", R.string.topic_strength, R.drawable.rp7),
        Topic("confidence", R.string.topic_confidence, R.drawable.cat29),
        Topic("dreams", R.string.topic_dreams, R.drawable.rp24),
        Topic("discipline", R.string.topic_discipline, R.drawable.rp35),
        Topic("morning", R.string.topic_morning, R.drawable.rp18),
        Topic("healing", R.string.topic_healing, R.drawable.rp14),
        Topic("fitness", R.string.topic_fitness, R.drawable.rp26),
        Topic("study", R.string.topic_study, R.drawable.rp17),
        Topic("friendship", R.string.topic_friendship, R.drawable.cat15),
        Topic("family", R.string.topic_family, R.drawable.rp36),
        Topic("wisdom", R.string.topic_wisdom, R.drawable.cat10),
        Topic("purpose", R.string.topic_purpose, R.drawable.cat31),
        Topic("change", R.string.topic_change, R.drawable.rp12),
        Topic("gratitude", R.string.topic_gratitude, R.drawable.rp15),
        Topic("kindness", R.string.topic_kindness, R.drawable.rp10),
        Topic("peace", R.string.topic_peace, R.drawable.rp3),
        Topic("leadership", R.string.topic_leadership, R.drawable.cat17),
        Topic("relationship", R.string.topic_relationship, R.drawable.cat23),
        Topic("romance", R.string.topic_romance, R.drawable.cat19),
        Topic("truth", R.string.topic_truth, R.drawable.cat3),
        Topic("mind", R.string.topic_mind, R.drawable.cat26),
        Topic("soul", R.string.topic_soul, R.drawable.cat8),
        Topic("faith", R.string.topic_faith, R.drawable.cat25),
        Topic("god", R.string.topic_god, R.drawable.cat27),
        Topic("philosophy", R.string.topic_philosophy, R.drawable.cat6),
        Topic("knowledge", R.string.topic_knowledge, R.drawable.cat12),
        Topic("education", R.string.topic_education, R.drawable.cat11),
        Topic("books", R.string.topic_books, R.drawable.cat9),
        Topic("poetry", R.string.topic_poetry, R.drawable.cat13),
        Topic("writing", R.string.topic_writing, R.drawable.cat16),
        Topic("arts", R.string.topic_arts, R.drawable.cat22),
        Topic("science", R.string.topic_science, R.drawable.cat7),
        Topic("humor", R.string.topic_humor, R.drawable.cat5),
        Topic("funny", R.string.topic_funny, R.drawable.cat28),
        Topic("death", R.string.topic_death, R.drawable.cat18),
    )

    private val bySlug = all.associateBy { it.slug }

    fun find(slug: String?): Topic? = bySlug[slug]
}
