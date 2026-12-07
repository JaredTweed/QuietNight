package dev.jaredtweed.quietnight

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import dev.jaredtweed.quietnight.util.LicenseInfo

/** Third-party license notices and the full Apache 2.0 text. */
class LicensesActivity : NightActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.gv_licenses_title)

        val scroll = pageScroll()
        val root = pageBody(scroll, bottomPadding = 32)
        root.add(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(iconButton(androidx.appcompat.R.drawable.abc_ic_ab_back_material,
                getString(androidx.appcompat.R.string.abc_action_bar_up_description)) { finish() },
                LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(8) })
            addView(heading(title.toString(), 30f), LinearLayout.LayoutParams(0, -2, 1f))
        }, 4)
        root.add(text(getString(R.string.gv_licenses_intro), color = colors.secondary), 12)

        val openSource = card(root, getString(R.string.gv_licenses_oss))
        openSource.addLibraries(LicenseInfo.openSource)
        if (LicenseInfo.proprietary.isNotEmpty()) {
            card(root, getString(R.string.gv_licenses_proprietary)).addLibraries(LicenseInfo.proprietary)
        }
        card(root, getString(R.string.gv_licenses_own))
            .add(text(getString(R.string.gv_licenses_own_body), color = colors.secondary), 12)
        card(root, getString(R.string.gv_licenses_apache)).add(text(readApache(), 12f, colors.secondary).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }, 12)

        applyPageInsets(scroll, scroll)
        setContentView(scroll)
    }

    private fun LinearLayout.addLibraries(libraries: List<Pair<String, String>>) {
        for ((name, licence) in libraries) {
            add(text(name, bold = true), 16)
            add(text(licence, color = colors.secondary), 2)
        }
    }

    private fun readApache(): String = try {
        resources.openRawResource(R.raw.license_apache_2_0).bufferedReader().use { reader ->
            reader.lineSequence().joinToString("\n") { it.trimStart() }
        }
    } catch (_: java.io.IOException) {
        "Apache License 2.0. Full text: https://www.apache.org/licenses/LICENSE-2.0"
    }
}
