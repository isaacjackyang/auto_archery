package com.autoarchery.app

import android.graphics.BitmapFactory
import org.apache.pdfbox.Loader
import com.autoarchery.app.data.local.entity.*
import com.autoarchery.app.data.repository.SessionDetailBundle
import com.autoarchery.app.ui.metrics.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReportTest {
    @Test fun pngAndPaginatedPdf() {
        val session = TrainingSessionEntity("s","a","18m · Sample",startedAt=1000000000L,
            distanceM=18,targetFaceCode="FACE_122CM",arrowsPerEnd=3,arrowDiameterMm=5f,
            deviceModel="test",cameraMode="test",createdAt=0,updatedAt=0,totalScore=99,
            totalArrows=11,avgScore=9f)
        val ends=(1..11).map { i ->
            TrainingEndEntity("e$i","s",i,0,status="COMPLETED",expectedArrowCount=3,detectedArrowCount=1,
                subtotalScore=9,xCount=0,tenCount=0,createdAt=0,updatedAt=0)
        }
        val rows=ends.associate { e -> e.id to listOf(ArrowShotEntity(e.id,e.id,1,0,9,false,3,0f,0f,0f,0f,
            .5f,9,false,0f,0f,resultStatus="CONFIRMED",inputMethod="MANUAL_ADD",announceText="")) }
        val report=SessionReport(SessionDetailBundle(session,ends,rows,emptyList(),null),false)
        val dir=File("build/report-test").apply {mkdirs()}
        val png=File(dir,"sample.png")
        png.outputStream().use {report.write(ExportFormat.PNG,it)}
        val image=BitmapFactory.decodeFile(png.absolutePath)
        assertEquals(1200,image.width)
        assertEquals(1600,image.height)
        assertNotEquals(image.getPixel(12,12),image.getPixel(12,1200))
        val pdf=File(dir,"sample.pdf")
        pdf.outputStream().use {report.write(ExportFormat.PDF,it)}
        Loader.loadPDF(pdf).use { document ->
            assertEquals(2,document.numberOfPages)
            for (page in document.pages) {
                val picture = page.resources.getXObject(org.apache.pdfbox.cos.COSName.getPDFName("Photo")) as org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
                assertEquals(1200, picture.width)
                assertEquals(1600, picture.height)
                assertEquals(1200 * 1600 * 3, picture.createInputStream().use { it.readBytes().size })
            }
        }
    }
}
