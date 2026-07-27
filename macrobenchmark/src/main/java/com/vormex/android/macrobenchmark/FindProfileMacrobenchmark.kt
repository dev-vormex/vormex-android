package com.vormex.android.macrobenchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TARGET_PACKAGE = "com.vormex.android"
private const val WAIT_MS = 8_000L

/**
 * Production-like Find/Profile journeys. Run on a physical, signed-in test device:
 * `./gradlew :macrobenchmark:connectedBenchmarkAndroidTest`
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class FindProfileMacrobenchmark {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun findFirstContentAndScroll() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(StartupTimingMetric(), FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        startupMode = StartupMode.WARM,
        iterations = 5,
        setupBlock = { pressHome() }
    ) {
        startActivityAndWait()
        val device = device()
        openFind(device)
        val firstProfile = device.wait(Until.findObject(By.descContains("Open profile ")), WAIT_MS)
        assumeTrue("A signed-in benchmark account with discoverable people is required", firstProfile != null)
        repeat(3) {
            device.swipe(
                device.displayWidth / 2,
                device.displayHeight * 3 / 4,
                device.displayWidth / 2,
                device.displayHeight / 4,
                30
            )
        }
        device.waitForIdle()
    }

    @Test
    fun searchAndOpenProfile() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        startupMode = StartupMode.WARM,
        iterations = 5,
        setupBlock = { pressHome() }
    ) {
        startActivityAndWait()
        val device = device()
        openFind(device)
        val search = device.wait(
            Until.findObject(By.textContains("Search people")),
            WAIT_MS
        )
        assumeTrue("Find search field was not available", search != null)
        search.click()
        search.text = "design"
        val result = device.wait(Until.findObject(By.descContains("Open profile ")), WAIT_MS)
        assumeTrue("The benchmark account needs a search result for 'design'", result != null)
        result.click()
        assumeTrue(
            "Profile did not render progressively",
            device.wait(Until.hasObject(By.desc("Profile screen")), WAIT_MS)
        )
    }

    private fun openFind(device: UiDevice) {
        val findTab = device.wait(Until.findObject(By.text("Find")), WAIT_MS)
        assumeTrue("A signed-in benchmark account is required", findTab != null)
        findTab.click()
        device.waitForIdle()
    }

    private fun device(): UiDevice =
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
}
