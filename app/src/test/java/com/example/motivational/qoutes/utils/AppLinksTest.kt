package com.example.motivational.qoutes.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URI

/**
 * The menu's and Settings' links: the privacy policy is the page declared in Play Console, and
 * "More apps" is the studio's developer page. The old links (a Google Sites page behind a
 * sign-in, a developer page that no longer exists) must not come back.
 */
class AppLinksTest {

    @Test
    fun privacyPolicyIsThePageDeclaredInPlayConsole() {
        val uri = URI(AppLinks.PRIVACY_POLICY)
        assertEquals("https", uri.scheme)
        assertEquals("dailyquotes-f83a0.web.app", uri.host)
        assertEquals("/privacy", uri.path)
    }

    @Test
    fun moreAppsIsTheStudiosDeveloperPage() {
        val uri = URI(AppLinks.MORE_APPS)
        assertEquals("https", uri.scheme)
        assertEquals("play.google.com", uri.host)
        assertEquals("/store/apps/developer", uri.path)
        assertEquals("id=NANO+SOLUTIONS", uri.rawQuery)
    }

    @Test
    fun noScreenKeepsTheOldLinks() {
        val sources = File("src/main/java").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("no Kotlin sources found from ${File(".").absolutePath}", sources.isNotEmpty())
        val old = listOf("sites.google.com/view/daily-positive-quotes", "developer?id=Elite+Translator")
        for (file in sources) {
            val text = file.readText()
            for (link in old) {
                assertTrue("${file.name} still opens $link", !text.contains(link))
            }
        }
    }
}
