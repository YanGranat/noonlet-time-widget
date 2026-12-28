package app.noonlet

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.widget.LinearLayout

internal class AboutActivity : AppScreenActivity() {
    override val titleResource = R.string.about_app

    override fun buildContent(parent: LinearLayout) {
        val details = card(parent).apply { setPadding(dp(16), dp(24), dp(16), dp(24)) }
        details.addView(label(tr(R.string.app_name), 26f).apply {
            tag = "about-name"
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(-1, -2))
        details.addView(label(tr(R.string.app_description), 16f, palette.muted).apply {
            tag = "about-description"
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        @Suppress("DEPRECATION")
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        details.addView(label(tr(R.string.app_version_format, version), 14f, palette.muted).apply {
            tag = "about-version"
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) })

        val links = card(parent)
        fun link(label: Int, tag: String, path: String) {
            if (links.childCount > 0) divider(links)
            row(links, tr(label), tagValue = tag) {
                val url = Uri.parse("https://github.com/YanGranat/noonlet-time-widget$path")
                SettingsNavigation.open(this, Intent(Intent.ACTION_VIEW, url), R.string.link_unavailable)
            }
        }
        link(R.string.project_github, "action-github", "")
        link(R.string.report_issue, "action-report", "/issues/new")
        link(R.string.releases, "action-releases", "/releases")
        link(R.string.licenses, "action-licenses", "/tree/main/app/src/main/assets/licenses")
    }
}
