package com.kmnexus.codexmeter.widget.overview

import com.kmnexus.codexmeter.domain.cat.CatHeadChooser
import com.kmnexus.codexmeter.domain.cat.CatHeadInputs
import com.kmnexus.codexmeter.domain.cat.CatMemory
import java.time.Instant

/** 從小工具的帳號列＋貓的記憶，整理出選貓頭要的資料（小工具與常駐通知共用）。 */
object OverviewCatHead {
    fun inputs(rows: List<OverviewRow>, memory: CatMemory?, now: Instant): CatHeadInputs = CatHeadInputs(
        blackHome = memory?.blackHome == true,
        widgetFedAt = memory?.events?.widgetFedAt,
        watchCandidates = rows.mapNotNull { row ->
            val id = row.localAccountId ?: return@mapNotNull null
            val percent = row.main?.takeIf { !it.isBalance }?.percent ?: return@mapNotNull null
            val underUsing = QuotaPaceCalculator.pace(row, now) == QuotaPace.UnderUsing
            (id to percent).takeIf { underUsing && percent >= CatHeadChooser.WATCH_MIN_PERCENT }
        }.toMap(),
        capturedAt = now,
    )
}
