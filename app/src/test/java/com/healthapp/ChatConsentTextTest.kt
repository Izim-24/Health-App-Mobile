package com.healthapp

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** The "use my data" switch must say everything the summary sends (ChatContextBuilder) and where it goes. */
class ChatConsentTextTest {
    private fun text(dir: String): String {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$dir/strings.xml"))
        val nodes = doc.getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) }.first { it.attributes.getNamedItem("name").nodeValue == "chat_use_my_data_sub" }.textContent
    }

    @Test fun vietnamese_listsSensitiveParts_andTheAiService() {
        val t = text("values").lowercase()
        listOf("huyết áp", "đường huyết", "cân nặng", "giấc ngủ", "tâm trạng", "thuốc", "dịch vụ ai").forEach { assertTrue("missing '$it' in: $t", it in t) }
    }

    @Test fun english_listsSensitiveParts_andTheAiService() {
        val t = text("values-en").lowercase()
        listOf("blood pressure", "glucose", "weight", "sleep", "mood", "medication", "ai service").forEach { assertTrue("missing '$it' in: $t", it in t) }
    }
}
