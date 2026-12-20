package com.upiaudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The file rules and naming for added sounds (SoundLibrary's pure helpers). */
class SoundRulesTest {
    @Test fun tidiesFileNames() =
        assertEquals("Cash register sound effect meme mp3", SoundLibrary.tidyName("cash-register-sound-effect-meme-mp3.mp3"))
    @Test fun underscoresBecomeSpaces() = assertEquals("Bruh sound (1)", SoundLibrary.tidyName("bruh_sound (1).m4a"))
    @Test fun blankNameFallsBack() = assertEquals("Sound", SoundLibrary.tidyName("@@@.mp3"))
    @Test fun noLeadingDot() = assertEquals("Hidden", SoundLibrary.tidyName("..hidden", stripExtension = false))
    @Test fun typedNameKeepsDotsAndHyphens() = assertEquals("Mr. Bean cha-ching", SoundLibrary.tidyName("Mr. Bean cha-ching", stripExtension = false))
    @Test fun longNamesAreCut() = assertEquals(SoundLibrary.MAX_NAME, SoundLibrary.tidyName("a".repeat(100) + ".mp3").length)

    @Test fun shortClipIsFine() = assertNull(SoundLibrary.problem("ok.mp3", 20_000, 1_300))
    @Test fun tenSecondsIsTheLimit() = assertNull(SoundLibrary.problem("ok.mp3", 20_000, 10_000))
    @Test fun encoderPaddingIsAllowed() = assertNull(SoundLibrary.problem("ok.mp3", 20_000, 10_031))
    @Test fun justOverTheLimitSaysItsLength() = assertEquals(
        "Clip.mp3 is 11 s long. Sounds can be up to 10 s: trim it and add it again.",
        SoundLibrary.problem("Clip.mp3", 20_000, 10_600),
    )
    @Test fun keepsHindiVowelSigns() = assertEquals("किताब धन्यवाद", SoundLibrary.tidyName("किताब_धन्यवाद.mp3"))
    @Test fun songIsTooLong() = assertEquals(
        "Song.mp3 is 3:42 long. Sounds can be up to 10 s: trim it and add it again.",
        SoundLibrary.problem("Song.mp3", 4_000_000, 222_000),
    )
    @Test fun tooBig() = assertEquals(
        "Big.wav is 6.0 MB. Sounds can be up to 5 MB: pick a shorter clip.",
        SoundLibrary.problem("Big.wav", 6L * 1024 * 1024, 2_000),
    )
    @Test fun notAudio() = assertEquals(
        "notes.pdf isn't audio this phone can play. Try an MP3 or M4A.",
        SoundLibrary.problem("notes.pdf", 1_000, null),
    )

    @Test fun lengths() {
        assertEquals("1.3 s", SoundLibrary.length(1_340))
        assertEquals("10 s", SoundLibrary.length(9_960))
        assertEquals("42 s", SoundLibrary.length(42_000))
        assertEquals("3:42", SoundLibrary.length(222_000))
    }
}
