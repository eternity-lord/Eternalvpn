package com.eternalvpn.parser

import com.eternalvpn.parser.support.runSuites
import org.junit.Assert.assertTrue
import org.junit.Test

/** JUnit facade over the plain-Kotlin suites so Gradle and the local harness share one implementation. */
class ParserJUnitTest {

    @Test
    fun parserSuite() {
        assertTrue(runSuites(com.eternalvpn.parser.parserSuite()))
    }

    @Test
    fun importerSuite() {
        assertTrue(runSuites(com.eternalvpn.parser.importerSuite()))
    }
}
