package com.spectraq.app.report

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class ReportCoreContractTest {

    // The shared report contract (contracts/) lives in the full SpectraQ repository, next to the server.
    // This public app-only copy does not ship it, so these two tests are skipped here, with this reason.
    @Before
    fun needsContracts() {
        assumeTrue(
            "contracts/ folder not in this checkout: shared report contract tests skipped",
            File("../../contracts/MANIFEST.sha256").exists()
        )
    }

    @Test
    fun testManifestSha256Matches() {
        val contractsDir = File("../../contracts")
        val manifestFile = File(contractsDir, "MANIFEST.sha256")
        assertTrue("MANIFEST.sha256 must exist", manifestFile.exists())

        val digest = MessageDigest.getInstance("SHA-256")
        val lines = manifestFile.readLines().map { it.trim() }.filter { it.isNotEmpty() }
        assertTrue("MANIFEST.sha256 must not be empty", lines.isNotEmpty())

        for (line in lines) {
            val parts = line.split("\\s+".toRegex(), limit = 2)
            assertEquals("Invalid manifest line: $line", 2, parts.size)
            val expectedSha = parts[0]
            val relativePath = parts[1]

            val targetFile = File(contractsDir, relativePath)
            assertTrue("File in manifest does not exist: $targetFile", targetFile.exists())
            val actualSha = digest.digest(targetFile.readBytes()).joinToString("") { "%02x".format(it) }
            assertEquals("SHA-256 mismatch for $relativePath", expectedSha, actualSha)
        }
    }

    @Test
    fun testAllContractCasesMatchExpected() {
        val casesDir = File("../../contracts/report-cases")
        assertTrue("report-cases dir must exist", casesDir.exists() && casesDir.isDirectory)

        val caseFiles = casesDir.listFiles { _, name -> name.endsWith(".json") }?.sortedBy { it.name } ?: emptyList()
        assertTrue("The test fails if there are fewer than 14 cases. Found: ${caseFiles.size}", caseFiles.size >= 14)

        val knowledge = FileKnowledgeSource(File("../../contracts/knowledge"))

        for (file in caseFiles) {
            val jsonStr = file.readText(Charsets.UTF_8)
            val caseObj = JSONObject(jsonStr)
            val name = caseObj.optString("name", file.name)
            val input = caseObj.getJSONObject("input")
            val expected = caseObj.getJSONObject("expected")

            val actual = ReportCore.build(input, knowledge)
            try {
                assertJsonEquals(expected, actual, "$")
            } catch (e: Throwable) {
                throw AssertionError(
                    "Case failed: ${file.name} ($name): ${e.message}\nExpected: ${expected.toString(2)}\nActual: ${actual.toString(2)}",
                    e
                )
            }
        }
    }

    private fun assertJsonEquals(expected: Any?, actual: Any?, path: String) {
        if (expected == null || expected == JSONObject.NULL) {
            assertTrue("At $path: expected null but got $actual", actual == null || actual == JSONObject.NULL)
            return
        }
        if (actual == null || actual == JSONObject.NULL) {
            fail("At $path: expected $expected but got null")
        }

        when (expected) {
            is JSONObject -> {
                assertTrue("At $path: expected JSONObject but got ${actual!!::class.java.simpleName}", actual is JSONObject)
                val actObj = actual as JSONObject

                val expKeys = mutableSetOf<String>()
                val expIt = expected.keys()
                while (expIt.hasNext()) expKeys.add(expIt.next())

                val actKeys = mutableSetOf<String>()
                val actIt = actObj.keys()
                while (actIt.hasNext()) actKeys.add(actIt.next())

                assertEquals("At $path: keys mismatch", expKeys, actKeys)

                for (key in expKeys) {
                    assertJsonEquals(expected.get(key), actObj.get(key), "$path.$key")
                }
            }
            is JSONArray -> {
                assertTrue("At $path: expected JSONArray but got ${actual!!::class.java.simpleName}", actual is JSONArray)
                val actArr = actual as JSONArray
                assertEquals("At $path: array length mismatch", expected.length(), actArr.length())
                for (i in 0 until expected.length()) {
                    assertJsonEquals(expected.get(i), actArr.get(i), "$path[$i]")
                }
            }
            is Number -> {
                assertTrue("At $path: expected Number but got ${actual!!::class.java.simpleName} ($actual)", actual is Number)
                val expD = expected.toDouble()
                val actD = (actual as Number).toDouble()
                assertTrue(
                    "At $path: numbers not equal: expected $expected, actual $actual",
                    Math.abs(expD - actD) < 1e-6
                )
            }
            is Boolean -> {
                assertTrue("At $path: expected Boolean but got ${actual!!::class.java.simpleName} ($actual)", actual is Boolean)
                assertEquals("At $path: boolean mismatch", expected, actual)
            }
            is String -> {
                assertTrue("At $path: expected String but got ${actual!!::class.java.simpleName} ($actual)", actual is String)
                assertEquals("At $path: string mismatch", expected, actual)
            }
            else -> {
                assertEquals("At $path: value mismatch", expected, actual)
            }
        }
    }
}
