package jp.toastkid.web.video.play

import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlaySpeedScriptFactoryTest {

    private lateinit var subject: PlaySpeedScriptFactory

    @Before
    fun setUp() {
        subject = PlaySpeedScriptFactory()
    }

    @Test
    fun test() {
        val script = subject.make(1.2)

        assertTrue(script.contains("player.playbackRate(1.2);"))
    }

}