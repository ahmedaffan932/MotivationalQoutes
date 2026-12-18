package com.example.motivational.qoutes.utils

import android.graphics.Rect
import android.view.LayoutInflater
import android.widget.LinearLayout
import androidx.annotation.StringRes
import androidx.core.view.children
import androidx.core.view.doOnLayout
import com.example.motivational.qoutes.R
import com.example.motivational.qoutes.database.QuotModel
import com.example.motivational.qoutes.database.SEASON_CATEGORY
import com.example.motivational.qoutes.databinding.ItemSeasonChipBinding
import java.time.LocalDate

data class SeasonGroup(val tag: String?, @StringRes val label: Int)

object Season {
    val groups = listOf(
        SeasonGroup(null, R.string.ny_all),
        SeasonGroup("everyone", R.string.ny_everyone),
        SeasonGroup("family", R.string.ny_family),
        SeasonGroup("friends", R.string.ny_friends),
        SeasonGroup("love", R.string.ny_love),
        SeasonGroup("colleagues", R.string.ny_colleagues),
        SeasonGroup("funny", R.string.ny_funny),
        SeasonGroup("status", R.string.ny_status),
        SeasonGroup("motivation", R.string.ny_motivation),
        SeasonGroup("resolutions", R.string.ny_resolutions),
        SeasonGroup("classic", R.string.ny_classic)
    )

    val backgrounds = intArrayOf(
        R.drawable.ny_bg_01, R.drawable.ny_bg_02, R.drawable.ny_bg_03, R.drawable.ny_bg_04,
        R.drawable.ny_bg_05, R.drawable.ny_bg_06, R.drawable.ny_bg_07, R.drawable.ny_bg_08,
        R.drawable.ny_bg_09, R.drawable.ny_bg_10, R.drawable.ny_bg_11, R.drawable.ny_bg_12,
        R.drawable.ny_bg_13, R.drawable.ny_bg_14, R.drawable.ny_bg_15, R.drawable.ny_bg_16
    )

    fun background(index: Int) = backgrounds[Math.floorMod(index, backgrounds.size)]

    fun nextBackground(index: Int) = (Math.floorMod(index, backgrounds.size) + 1) % backgrounds.size

    fun isSeasonal(model: QuotModel?) = model?.Category == SEASON_CATEGORY

    fun filter(rows: List<QuotModel>, tag: String?) =
        if (tag == null) rows else rows.filter { tag in it.Tags }

    fun cardText(model: QuotModel) =
        if (model.Author.isBlank()) model.Quote else "${model.Quote}\n\n— ${model.Author}"

    private val start = LocalDate.of(2026, 12, 1)
    private val end = LocalDate.of(2027, 1, 15)

    fun isOn(today: LocalDate) = today in start..end

    fun fillGroups(
        container: LinearLayout, groups: List<SeasonGroup>, selectedTag: String?, onPick: (String?) -> Unit
    ) {
        val inflater = LayoutInflater.from(container.context)
        container.removeAllViews()
        for (group in groups) {
            val chip = ItemSeasonChipBinding.inflate(inflater, container, false).root
            chip.setText(group.label)
            chip.tag = group.tag
            chip.setOnClickListener { onPick(group.tag) }
            container.addView(chip)
        }
        selectGroup(container, selectedTag)
    }

    fun selectGroup(container: LinearLayout, tag: String?) {
        for (chip in container.children) {
            chip.isSelected = chip.tag == tag
            if (chip.isSelected) chip.doOnLayout {
                chip.requestRectangleOnScreen(Rect(0, 0, chip.width, chip.height))
            }
        }
    }
}
