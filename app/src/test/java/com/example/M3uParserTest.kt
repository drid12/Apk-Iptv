package com.example

import com.example.data.m3u.M3uParser
import org.junit.Assert.assertEquals
import org.junit.Test

class M3uParserTest {

    @Test
    fun parseExtendedM3u_extractsMetadataAndChannels() {
        val sample = """
            #EXTM3U
            #EXTINF:-1 tvg-id="doc-1" tvg-logo="https://example.com/logo.png" group-title="Documentary",Earth Horizon HD
            https://stream.example.com/live/earth.m3u8
            #EXTINF:-1 group-title="Music",Acoustic Radio TV
            http://stream.example.com/music/live.ts
        """.trimIndent()

        val channels = M3uParser.parse(sample)

        assertEquals(2, channels.size)
        assertEquals("Earth Horizon HD", channels[0].name)
        assertEquals("Documentary", channels[0].groupTitle)
        assertEquals("https://example.com/logo.png", channels[0].logoUrl)
        assertEquals("doc-1", channels[0].tvgId)
        assertEquals("https://stream.example.com/live/earth.m3u8", channels[0].streamUrl)

        assertEquals("Acoustic Radio TV", channels[1].name)
        assertEquals("Music", channels[1].groupTitle)
    }

    @Test
    fun parsePlainUrls_derivesNamesAndUsesDefaultGroup() {
        val sample = """
            #EXTM3U
            https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8
        """.trimIndent()

        val channels = M3uParser.parse(sample, defaultGroup = "Imported")

        assertEquals(1, channels.size)
        assertEquals("x36xhzz", channels[0].name)
        assertEquals("Imported", channels[0].groupTitle)
    }
}
