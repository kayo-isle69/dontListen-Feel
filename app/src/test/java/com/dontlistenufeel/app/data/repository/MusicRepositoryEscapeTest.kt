package com.dontlistenufeel.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicRepositoryEscapeTest {
    @Test
    fun `escapeLike escapes SQL wildcard characters safely`() {
        assertEquals("100\\%\\_feel\\\\mix", MusicRepository.escapeLike("100%_feel\\mix"))
        assertEquals("daft punk", MusicRepository.escapeLike("daft punk"))
    }
}
