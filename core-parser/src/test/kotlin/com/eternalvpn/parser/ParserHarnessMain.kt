package com.eternalvpn.parser

import com.eternalvpn.parser.support.runSuites

/**
 * Local verification entry point: `kotlin ParserHarnessMain.kt` compiled
 * together with the module sources. Runs the same suites as the JUnit tests.
 */
fun main() {
    val ok = runSuites(parserSuite(), importerSuite())
    if (!ok) kotlin.system.exitProcess(1)
}
