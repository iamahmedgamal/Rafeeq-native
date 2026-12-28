package eg.rafeeq.app.schools.ui

import eg.rafeeq.app.schools.BundledSchoolsSource
import eg.rafeeq.app.schools.NoSchoolsSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchoolCacheReviewTest {
    @Test fun warmCacheOnlyChecksLocalBundle() {
        assertFalse(SchoolsLoader.refreshOnEntry(false, NoSchoolsSource))
        assertTrue(SchoolsLoader.refreshOnEntry(true, NoSchoolsSource))
        assertTrue(SchoolsLoader.refreshOnEntry(false, BundledSchoolsSource { null }))
    }
}
