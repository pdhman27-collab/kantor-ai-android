package com.muse.kantorai

import com.muse.kantorai.engine.CommandType
import com.muse.kantorai.engine.DirectorEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class DirectorEngineTest {

    @Test
    fun classifyCampaign() {
        assertEquals(
            CommandType.KAMPANYE,
            DirectorEngine.classify("Buatkan kampanye serum niacinamide")
        )
    }

    @Test
    fun classifyPublish() {
        assertEquals(CommandType.PUBLIKASI, DirectorEngine.classify("posting sekarang"))
    }

    @Test
    fun classifyGreeting() {
        assertEquals(CommandType.SAPAAN, DirectorEngine.classify("Halo, apa kabar?"))
    }

    @Test
    fun extractProduct() {
        assertEquals(
            "serum niacinamide",
            DirectorEngine.extractProduct("Buatkan kampanye serum niacinamide")
        )
    }

    @Test
    fun extractProductFallback() {
        assertEquals("produk", DirectorEngine.extractProduct("Buatkan kampanye"))
    }

    @Test
    fun mentionedEmployees() {
        assertEquals(
            listOf("Citra"),
            DirectorEngine.mentionedEmployees("Halo @Citra, risetnya bagaimana?")
        )
    }

    @Test
    fun researchDraftIsLocal() {
        val draft = DirectorEngine.researchDraft("kopi")
        assert(draft.contains("Draf lokal"))
    }
}
