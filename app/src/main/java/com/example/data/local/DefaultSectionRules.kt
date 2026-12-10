package com.example.data.local

import com.example.data.model.SectionBlockRule

object DefaultSectionRules {

    /**
     * #67 (batch 6): the Telegram Search Box section limit was REMOVED
     * at Mehdi's explicit order. The seeded default is gone from
     * [getDefaultRules]; this name is kept only so the repository can
     * delete rows older installs already stored (and filter the rule
     * out of restored backups) — it must never be seeded again.
     */
    const val REMOVED_TELEGRAM_SEARCH_SECTION_NAME = "Telegram Search Box"

    fun getDefaultRules(): List<SectionBlockRule> {
        return listOf(
            SectionBlockRule(
                targetPackage = "com.instagram.android",
                sectionName = "Instagram Reels & Explore",
                triggerPattern = "reels|ریلز|clips_viewer",
                viewIdPattern = "clips_viewer|reel_viewer|clips_video_container|clips_tab",
                isEnabled = false
            ),
            SectionBlockRule(
                targetPackage = "com.google.android.youtube",
                sectionName = "YouTube Shorts Feed",
                triggerPattern = "shorts|reel_player",
                viewIdPattern = "reel_recycler|reel_player_page_container|shorts_tab",
                isEnabled = false
            )
        )
    }
}
