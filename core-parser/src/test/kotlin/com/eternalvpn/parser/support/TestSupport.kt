package com.eternalvpn.parser.support

/**
 * Dependency-free test harness.
 *
 * Test cases are plain Kotlin functions, so the exact same suite can be run by
 * JUnit (see the `*JUnitTest` classes) and by the local `main` harness that is
 * used to verify the module without a full Android build.
 */

data class TestCase(val name: String, val body: () -> Unit)

class CheckFailed(message: String) : Throwable(message)

fun check(condition: Boolean, message: String) {
    if (!condition) throw CheckFailed(message)
}

fun checkEquals(expected: Any?, actual: Any?, message: String = "") {
    if (expected != actual) {
        throw CheckFailed("${message.ifBlank { "values differ" }}: expected <$expected> but was <$actual>")
    }
}

fun checkNear(expected: Double, actual: Double, tolerance: Double, message: String) {
    if (kotlin.math.abs(expected - actual) > tolerance) {
        throw CheckFailed("$message: expected ~$expected ±$tolerance but was $actual")
    }
}

fun checkTrue(value: Boolean, message: String) = check(value, message)

data class CaseFailure(val caseName: String, val message: String)

data class SuiteResult(
    val suiteName: String,
    val passed: Int,
    val failures: List<CaseFailure>,
) {
    val total: Int get() = passed + failures.size
    val ok: Boolean get() = failures.isEmpty()
}

class Suite(val name: String, val cases: List<TestCase>) {
    fun run(): SuiteResult {
        var passed = 0
        val failures = ArrayList<CaseFailure>()
        for (case in cases) {
            try {
                case.body()
                passed++
                println("  PASS  ${case.name}")
            } catch (t: Throwable) {
                failures += CaseFailure(case.name, t.message ?: t.toString())
                println("  FAIL  ${case.name}: ${t.message ?: t}")
            }
        }
        return SuiteResult(name, passed, failures)
    }
}

/** Entry point used by both JUnit wrappers and the local command line harness. */
fun runSuites(vararg suites: Suite): Boolean {
    var allOk = true
    val results = suites.map { it.run() }
    for (result in results) {
        val status = if (result.ok) "OK  " else "FAIL"
        println("[$status] ${result.suiteName}: ${result.passed}/${result.total} passed")
        if (!result.ok) {
            allOk = false
            result.failures.forEach { println("        - ${it.caseName}: ${it.message}") }
        }
    }
    println(if (allOk) "ALL SUITES PASSED" else "SOME SUITES FAILED")
    return allOk
}

fun suite(name: String, vararg cases: TestCase): Suite = Suite(name, cases.toList())

fun case(name: String, body: () -> Unit): TestCase = TestCase(name, body)
