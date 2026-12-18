package eg.rafeeq.app.mushaf

import org.junit.Assert.assertEquals
import org.junit.Test

class MushafPackTest {

    @Test fun freshInstallDownloadsAll() {
        assertEquals(
            MushafPackLogic.Action.DOWNLOAD,
            MushafPackLogic.decide(cachedPages = 0, installedVersion = 0, manifestVersion = 1),
        )
    }

    @Test fun partialPackResumesOnlyMissing() {
        assertEquals(
            MushafPackLogic.Action.RESUME,
            MushafPackLogic.decide(cachedPages = 300, installedVersion = 0, manifestVersion = 1),
        )
    }

    @Test fun completePackAfterApkUpdateDoesNothing() {
        assertEquals(
            MushafPackLogic.Action.NONE,
            MushafPackLogic.decide(cachedPages = 604, installedVersion = 1, manifestVersion = 1),
        )
    }

    @Test fun newerManifestRefreshesCompletePack() {
        assertEquals(
            MushafPackLogic.Action.REFRESH,
            MushafPackLogic.decide(cachedPages = 604, installedVersion = 1, manifestVersion = 2),
        )
    }

    @Test fun incompleteRunEarnsNoVersion() {
        assertEquals(0, MushafPackLogic.versionAfterRun(603, 604, 0, 2))
        assertEquals(2, MushafPackLogic.versionAfterRun(604, 604, 1, 2))
        assertEquals(1, MushafPackLogic.versionAfterRun(604, 604, 0, 0))
    }

    @Test fun percentClamps() {
        assertEquals(0, MushafPackLogic.percent(0, 604))
        assertEquals(49, MushafPackLogic.percent(300, 604))
        assertEquals(100, MushafPackLogic.percent(999, 604))
    }
}
