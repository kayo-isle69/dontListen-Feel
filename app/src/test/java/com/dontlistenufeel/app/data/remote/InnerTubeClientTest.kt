package com.dontlistenufeel.app.data.remote

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

class InnerTubeClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: InnerTubeClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = InnerTubeClient(
            okHttpClient = OkHttpClient(),
            baseUrl = server.url("").toString().trimEnd('/'),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `searchSongs parses musicResponsiveListItemRenderer and picks largest thumbnail`() = runTest {
        val responseJson = """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "musicShelfRenderer": {
                          "contents": [{
                            "musicResponsiveListItemRenderer": {
                              "playlistItemData": { "videoId": "dQw4w9WgXcQ" },
                              "thumbnail": {
                                "musicThumbnailRenderer": {
                                  "thumbnail": {
                                    "thumbnails": [
                                      { "url": "https://img.example/small.jpg", "width": 60 },
                                      { "url": "https://img.example/large.jpg", "width": 544 }
                                    ]
                                  }
                                }
                              },
                              "flexColumns": [
                                {
                                  "musicResponsiveListItemFlexColumnRenderer": {
                                    "text": { "runs": [{ "text": "Midnight City" }] }
                                  }
                                },
                                {
                                  "musicResponsiveListItemFlexColumnRenderer": {
                                    "text": {
                                      "runs": [
                                        { "text": "Song" },
                                        { "text": " • " },
                                        { "text": "M83" },
                                        { "text": " • " },
                                        { "text": "Hurry Up, We're Dreaming" },
                                        { "text": " • " },
                                        { "text": "4:03" }
                                      ]
                                    }
                                  }
                                }
                              ]
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(responseJson))

        val tracks = client.searchSongs("midnight city")
        assertEquals(1, tracks.size)
        val track = tracks.first()
        assertEquals("yt_dQw4w9WgXcQ", track.id)
        assertEquals("dQw4w9WgXcQ", track.streamId)
        assertEquals("Midnight City", track.title)
        assertEquals("M83", track.artist)
        assertEquals("Hurry Up, We're Dreaming", track.album)
        assertEquals(243_000L, track.durationMs)
        assertEquals("https://img.example/large.jpg", track.artworkUrl)
    }

    @Test
    fun `fetchRadioUpNext parses playlistPanelVideoRenderer and excludes seed video`() = runTest {
        val radioJson = """
            {
              "contents": {
                "singleColumnMusicWatchNextResultsRenderer": {
                  "playlistPanelRenderer": {
                    "contents": [
                      {
                        "playlistPanelVideoRenderer": {
                          "videoId": "seed123",
                          "title": { "runs": [{ "text": "Seed Track" }] },
                          "shortBylineText": { "runs": [{ "text": "Seed Artist" }] },
                          "lengthText": { "runs": [{ "text": "3:10" }] }
                        }
                      },
                      {
                        "playlistPanelVideoRenderer": {
                          "videoId": "next456",
                          "title": { "runs": [{ "text": "Next Track" }] },
                          "shortBylineText": { "runs": [{ "text": "Radio Artist" }] },
                          "lengthText": { "runs": [{ "text": "3:45" }] }
                        }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(radioJson))

        val radio = client.fetchRadioUpNext("seed123")
        assertEquals(1, radio.size)
        assertEquals("next456", radio.first().streamId)
        assertEquals("Next Track", radio.first().title)
        assertEquals(225_000L, radio.first().durationMs)
    }

    @Test
    fun `resolve prefers highest bitrate direct m4a audio format and ignores video formats`() = runTest {
        val playerJson = """
            {
              "streamingData": {
                "adaptiveFormats": [
                  {
                    "mimeType": "video/mp4; codecs=\"avc1.640028\"",
                    "bitrate": 2500000,
                    "url": "https://cdn.example/video.mp4"
                  },
                  {
                    "mimeType": "audio/webm; codecs=\"opus\"",
                    "bitrate": 160000,
                    "contentLength": "4100000",
                    "url": "https://cdn.example/audio.webm"
                  },
                  {
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "bitrate": 128000,
                    "contentLength": "3800000",
                    "url": "https://cdn.example/audio128.m4a"
                  },
                  {
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "bitrate": 256000,
                    "contentLength": "7200000",
                    "url": "https://cdn.example/audio256.m4a"
                  }
                ]
              }
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(playerJson))

        val stream = client.resolve("vid1")
        assertNotNull(stream)
        assertEquals("https://cdn.example/audio256.m4a", stream!!.url)
        assertEquals("m4a", stream.fileExtension)
        assertEquals("audio/mp4", stream.mimeType)
        assertEquals(256000, stream.bitrateBps)
        assertEquals(7200000L, stream.contentLengthBytes)
        assertEquals(InnerTubeClient.ANDROID_VR_USER_AGENT, stream.userAgent)
    }

    @Test
    fun `resolve maps audio webm to webm extension instead of ogg opus`() = runTest {
        val playerJson = """
            {
              "streamingData": {
                "adaptiveFormats": [
                  {
                    "mimeType": "audio/webm; codecs=\"opus\"",
                    "bitrate": 160000,
                    "contentLength": "4100000",
                    "url": "https://cdn.example/audio.webm"
                  }
                ]
              }
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(playerJson))

        val stream = client.resolve("vid2")
        assertNotNull(stream)
        assertEquals("webm", stream!!.fileExtension)
        assertEquals("audio/webm", stream.mimeType)
    }

    @Test
    fun `searchArtists parses artist card and best thumbnail`() = runTest {
        val artistJson = """
            {
              "contents": {
                "musicShelfRenderer": {
                  "contents": [{
                    "musicResponsiveListItemRenderer": {
                      "thumbnail": {
                        "musicThumbnailRenderer": {
                          "thumbnail": {
                            "thumbnails": [
                              { "url": "https://img.example/artist-lg.jpg", "width": 544 }
                            ]
                          }
                        }
                      },
                      "flexColumns": [
                        {
                          "musicResponsiveListItemFlexColumnRenderer": {
                            "text": { "runs": [{ "text": "The Weeknd" }] }
                          }
                        },
                        {
                          "musicResponsiveListItemFlexColumnRenderer": {
                            "text": { "runs": [{ "text": "Artist • 36M subscribers" }] }
                          }
                        }
                      ]
                    }
                  }]
                }
              }
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(artistJson))

        val artists = client.searchArtists("the weeknd")
        assertEquals(1, artists.size)
        assertEquals("The Weeknd", artists.first().name)
        assertEquals("https://img.example/artist-lg.jpg", artists.first().artworkUrl)
    }

    @Test
    fun `parseDurationToMs handles mm ss, hh mm ss, and invalid inputs`() {
        assertEquals(225_000L, InnerTubeClient.parseDurationToMs("3:45"))
        assertEquals(3_909_000L, InnerTubeClient.parseDurationToMs("1:05:09"))
        assertEquals(0L, InnerTubeClient.parseDurationToMs("LIVE"))
    }
}
