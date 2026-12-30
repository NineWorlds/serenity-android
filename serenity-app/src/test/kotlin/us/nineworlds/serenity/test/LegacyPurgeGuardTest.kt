package us.nineworlds.serenity.test

import assertk.assertThat
import assertk.assertions.isEmpty
import java.io.File
import org.junit.Test

/**
 * SPEC-002 Task 9.1 (Phase 9) — legacy-purge completeness guard.
 *
 * Asserts zero *code* references to any purged legacy class or layout resource
 * across `serenity-app/src/main` (Kotlin/Java sources, XML resources, manifest).
 *
 * RED if any dangling reference exists; GREEN only when the purge inventory is
 * complete. Class tokens are matched as bare identifiers (any occurrence on a
 * code line is a violation); layout tokens are matched only as *qualified*
 * resource references (`R.layout.x`, `@layout/x`) so generic words can't
 * false-positive.
 *
 * Comment-only mentions ("strangling legacy ServerSelectionActivity") are
 * legitimate historical context and are excluded: comment-only lines and lines
 * inside `/* */` or `<!-- -->` blocks are skipped — including single-line
 * `<!-- ... -->` comments and the closing `-->` line of a multi-line comment —
 * so a dangling *code* reference always remains reportable.
 */
class LegacyPurgeGuardTest {

    /** Purged class names — must not appear as code references. */
    private val purgedClassTokens: List<String> = listOf(
        "ServerSelectionActivity",
        "LeanbackSettingsActivity",
        "SettingsFragment",
        "ManualServerActivity",
        "ManualServerSettingsFragment",
        "OverscanSetupActivity",
        "TextClock",
        "SearchActivity",
        "MovieSearchFragment",
        "CardPresenter",
        "MainMenuVideoContentVerticalGridFragment",
        "MainMenuFragment",
        "MainMenuPresenter",
        "MainMenuView",
        "MainPresenter",
        "MainView",
        "MainMenuTextViewAdapter",
        "GalleryOnItemClickListener",
        "GalleryOnItemSelectedListener",
        "DetailsActivity",
        "DetailsFragment",
        "DetailsMVPPresenter",
        "DetailsView",
        "SerenityPagingDataAdapter",
        "ActionPresenterSelector",
        "CategoryVideoPresenter",
        "DetailsOverviewLogoPresenter",
        "DetailsOverviewRow",
        "EpisodeVideoPresenter",
        "FullWidthDetailsOverviewRowPresenter",
        "MoviePresenter",
        "MoviePresenterViewHolder",
        "SeriesPresenter",
        "SeriesPresenterViewHolder",
        "VideoContentInfoPresenter",
        "ExoplayerVideoActivity",
        "ExoplayerPresenter",
        "SerenityPlayerListener",
        "VideoKeyCodeHandlerDelegate",
        "EventLogger",
        "ServerChannel",
        "LoginUserActivity",
        "LoginUserPresenter",
        "LoginUserContract",
        "LoginUserAdapter",
        "LoginUserViewHolder",
    )

    /**
     * Purged layout resource names — no qualified reference may remain.
     * Layouts that were *rehosted* rather than purged (`activity_main`,
     * `video_playback`, `movie_custom_actionbar`, `clock_layout`,
     * `poster_indicator_view`) are deliberately NOT listed.
     */
    private val purgedLayoutTokens: List<String> = listOf(
        "dialog_password_input",
        "overscan_setup",
        "activity_server_selection",
        "item_server_select_plex",
        "item_server_select_emby",
        "button_server_refresh",
        "button_server_manual_entry",
        "activity_movie_search_browser",
        "movie_search_leanback",
        "main_menu_view",
        "item_mainmenu",
        "activity_leanback_details",
        "details_layout",
        "fragment_details_layout",
        "include_tvshow_detail",
        "leanback_details_summary",
        "leanback_fullwidth_details_overview",
        "activity_exoplayer_video",
        "exo_player_view",
        "exo_player_control_view",
        "activity_login_user",
        "item_user_profile",
    )

    private fun moduleRoot(): File {
        val start = File(System.getProperty("user.dir"))
        var dir: File? = start
        while (dir != null) {
            if (dir.name == "serenity-app") return dir
            dir = dir.parentFile
        }
        error("Could not locate serenity-app module root from $start")
    }

    private fun sourceRoots(): List<File> = listOf(
        File(moduleRoot(), "src/main/kotlin"),
        File(moduleRoot(), "src/main/java"),
        File(moduleRoot(), "src/main/res"),
        File(moduleRoot(), "src/main/AndroidManifest.xml"),
    )

    private fun isCommentOnly(trimmed: String): Boolean =
        trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")

    private fun isClassViolation(line: String, token: String): Boolean =
        Regex("\\b$token\\b").containsMatchIn(line)

    private fun isLayoutViolation(line: String, token: String): Boolean =
        line.contains("R.layout.$token") || line.contains("@layout/$token")

    @Test
    fun `no dangling code references to purged legacy classes`() {
        val violations = scanSources(purgedClassTokens, ::isClassViolation)

        assertThat(violations).isEmpty()
    }

    @Test
    fun `no dangling code references to purged layout resources`() {
        val violations = scanSources(purgedLayoutTokens, ::isLayoutViolation)

        assertThat(violations).isEmpty()
    }

    private fun scanSources(
        tokens: List<String>,
        isViolation: (line: String, token: String) -> Boolean,
    ): List<String> {
        val violations = mutableListOf<String>()
        val roots = sourceRoots().filter { it.exists() }

        for (root in roots) {
            for (file in root.walkTopDown().filter { it.isFile }) {
                val lines = file.readLines()
                var inKotlinBlockComment = false
                var inXmlComment = false
                for ((index, rawLine) in lines.withIndex()) {
                    val trimmed = rawLine.trim()

                    // A line that OPENS a block comment is itself comment content;
                    // a line that CLOSES one is still inside the comment. Comment
                    // state is only mutated after the line has been classified.
                    val opensKotlin = trimmed.startsWith("/*") && !trimmed.endsWith("*/")
                    val opensXml = trimmed.startsWith("<!--") && !trimmed.endsWith("-->")
                    val closesKotlin = !opensKotlin && trimmed.contains("*/")
                    val closesXml = !opensXml && trimmed.endsWith("-->")
                    val inComment = inKotlinBlockComment || inXmlComment ||
                        opensKotlin || opensXml || closesKotlin || closesXml ||
                        isCommentOnly(trimmed)

                    if (opensKotlin) inKotlinBlockComment = true
                    if (closesKotlin) inKotlinBlockComment = false
                    if (opensXml) inXmlComment = true
                    if (closesXml) inXmlComment = false

                    if (inComment) continue

                    for (token in tokens) {
                        if (isViolation(rawLine, token)) {
                            violations += "${file.path}:${index + 1} contains \"$token\""
                        }
                    }
                }
            }
        }
        return violations
    }
}
