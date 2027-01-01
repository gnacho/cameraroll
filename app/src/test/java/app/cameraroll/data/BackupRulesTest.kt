package app.cameraroll.data

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

class BackupRulesTest {

    private fun parse(path: String) =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main", path)).documentElement

    /** Parent tag of every rule that leaves the cloud account out. */
    private fun excludedIn(rules: String): List<String> {
        val nodes = parse("res/xml/$rules.xml").getElementsByTagName("exclude")
        return (0 until nodes.length).map { nodes.item(it) as Element }
            .filter { it.getAttribute("domain") == "file" && it.getAttribute("path") == "datastore/cloud.preferences_pb" }
            .map { it.parentNode.nodeName }
    }

    @Test
    fun `the cloud account is left out of every backup`() {
        val app = parse("AndroidManifest.xml").getElementsByTagName("application").item(0) as Element
        assertEquals("@xml/data_extraction_rules", app.getAttribute("android:dataExtractionRules"))
        assertEquals("@xml/backup_rules", app.getAttribute("android:fullBackupContent"))
        assertEquals(listOf("cloud-backup", "device-transfer"), excludedIn("data_extraction_rules"))
        assertEquals(listOf("full-backup-content"), excludedIn("backup_rules"))
    }
}
