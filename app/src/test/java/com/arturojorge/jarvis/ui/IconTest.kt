package com.arturojorge.jarvis.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class IconTest {
    private fun res(path: String) = File("src/main/res/$path").readText()

    @Test
    fun `foreground y monochrome usan la forma del circulo`() {
        val core = orbPathData(54f, 54f, 24f, IDLE_ENERGY)
        val halo = orbPathData(54f, 54f, 30f, IDLE_ENERGY)
        val fg = res("drawable/ic_launcher_foreground.xml")
        assertTrue(fg.contains(core))
        assertTrue(fg.contains(halo))
        assertTrue(res("drawable/ic_launcher_monochrome.xml").contains(core))
    }

    @Test
    fun `los iconos adaptativos declaran monochrome`() {
        for (n in listOf("ic_launcher", "ic_launcher_round"))
            assertTrue(res("mipmap-anydpi-v26/$n.xml").contains("@drawable/ic_launcher_monochrome"))
    }
}
