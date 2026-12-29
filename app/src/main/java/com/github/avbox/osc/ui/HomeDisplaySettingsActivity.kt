package com.github.avbox.osc.ui

import android.content.Context
import android.content.Intent
import androidx.compose.ui.platform.ComposeView
import com.github.avbox.osc.R
import com.github.avbox.osc.ui.base.BaseActivity
import com.github.avbox.osc.ui.components.SheetHostScaffold
import com.github.avbox.osc.ui.page.HomeDisplaySettingsScreen
import com.github.avbox.osc.ui.theme.AVBoxTheme
import com.github.avbox.osc.ui.theme.enableTransparentEdgeToEdge

class HomeDisplaySettingsActivity : BaseActivity() {

    companion object {
        /** 初始定位到页内哪一节的 intent extra 键。 */
        const val EXTRA_SECTION = "section"

        /** 定位到「评分图标」节（设置主页「分级与徽章」入口用）。 */
        const val SECTION_RATING_BADGES = "rating_badges"

        fun start(context: Context, section: String? = null) {
            context.startActivity(
                Intent(context, HomeDisplaySettingsActivity::class.java).apply {
                    section?.let { putExtra(EXTRA_SECTION, it) }
                },
            )
        }
    }

    override fun shouldRefreshAutoSize(): Boolean = true

    override fun hideSysBar() {
    }

    override fun init() {
        enableTransparentEdgeToEdge()
        findViewById<ComposeView>(R.id.compose_view).setContent {
            AVBoxTheme {
                SheetHostScaffold {
                    HomeDisplaySettingsScreen(
                        onNavigateBack = { finish() },
                        initialSection = intent.getStringExtra(EXTRA_SECTION),
                    )
                }
            }
        }
    }
}
