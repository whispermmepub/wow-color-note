package com.whispermmepub.wowcolornote.voice

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ModelManagerTest {

    @Test
    fun downloadSizeLabelsMatchV112() {
        assertEquals(37, ModelManager.downloadMb(VoiceLanguage.MYANMAR))
        assertEquals(35, ModelManager.downloadMb(VoiceLanguage.ENGLISH))
    }

    @Test
    fun languageFromCodeDefaultsToMyanmar() {
        assertEquals(VoiceLanguage.MYANMAR, VoiceLanguage.fromCode("my"))
        assertEquals(VoiceLanguage.ENGLISH, VoiceLanguage.fromCode("en"))
        assertEquals(VoiceLanguage.MYANMAR, VoiceLanguage.fromCode(null))
        assertEquals(VoiceLanguage.MYANMAR, VoiceLanguage.fromCode("xx"))
    }

    @Test
    fun sha256HexMatchesKnownVector() {
        val tmp = Files.createTempFile("wow-note-test", ".bin").toFile()
        try {
            tmp.writeBytes("abc".toByteArray(Charsets.UTF_8))
            assertEquals(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                ModelManager.sha256Hex(tmp)
            )
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun modelSpecsArePinned() {
        // Guard against accidental edits: these hashes verify the downloads.
        assertEquals(35838550L, VoiceLanguage.MYANMAR.gzBytes)
        assertEquals(33400935L, VoiceLanguage.ENGLISH.gzBytes)
        assertEquals(false, ModelManager.vadFileSpec.optional)
        assertEquals(true, ModelManager.tinyparFileSpec.optional)
        assertEquals(File("my.tzf").name, VoiceLanguage.MYANMAR.modelName)
    }
}
