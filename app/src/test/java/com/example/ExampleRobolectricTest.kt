package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.studio.cloud.CloudEndpointValidator
import com.example.studio.data.StudioFileManager
import com.example.studio.data.StudioFolder
import com.example.studio.drawing.BoardExporter
import com.example.studio.drawing.BoardMode
import com.example.studio.drawing.BoardSlide
import com.example.studio.drawing.DrawStroke
import com.example.studio.drawing.DrawingTool
import com.example.studio.drawing.NormalizedPoint
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches RJ Smart Teaching Studio`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("RJ Smart Teaching Studio", appName)
    }

    @Test
    fun `file manager initializes all six teaching studio folders`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fm = StudioFileManager(context)
        StudioFolder.entries.forEach { folder ->
            assertTrue("Missing folder ${folder.folderName}", fm.folderDir(folder).exists())
        }
    }

    @Test
    fun `cloud endpoint validator enforces https and blocks private hosts`() {
        assertTrue(CloudEndpointValidator.validateHttpsUrl("https://cloud.rjacademy.org/api").isSuccess)
        assertTrue(CloudEndpointValidator.validateHttpsUrl("http://cloud.rjacademy.org/api").isFailure)
        assertTrue(CloudEndpointValidator.validateHttpsUrl("https://127.0.0.1/api").isFailure)
        assertTrue(CloudEndpointValidator.validateHttpsUrl("https://192.168.1.10/api").isFailure)
    }

    @Test
    fun `board exporter writes multi-slide pdf note`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fm = StudioFileManager(context)
        val outFile = fm.createTimestampedFile(StudioFolder.TEACHING_NOTES, "Test_Note", "pdf")
        val slide = BoardSlide(
            id = "s1",
            strokes = listOf(
                DrawStroke(
                    id = "st1",
                    tool = DrawingTool.LINE,
                    colorArgb = 0xFF1D63ED,
                    strokeWidthRatio = 0.01f,
                    start = NormalizedPoint(0.1f, 0.2f),
                    end = NormalizedPoint(0.8f, 0.2f)
                )
            )
        )
        val ok = BoardExporter.exportBoardToPdf(listOf(slide), BoardMode.WHITEBOARD, "RJ Coaching Classes", outFile)
        assertTrue(ok)
        assertTrue(outFile.exists() && outFile.length() > 0L)
    }
}
