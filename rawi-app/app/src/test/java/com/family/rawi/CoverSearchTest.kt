package com.family.rawi

import com.family.rawi.data.CoverSearch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CoverSearchTest {
    @Test fun apple() {
        val f = CoverSearch.apple("""{"resultCount":2,"results":[{"wrapperType":"audiobook","collectionName":"The Hound","artworkUrl100":"https://is1-ssl.mzstatic.com/image/thumb/Music/v4/ab/cover.jpg/100x100bb.jpg"},{"collectionName":"No art"}]}""")
        assertEquals(1, f.size)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/Music/v4/ab/cover.jpg/300x300bb.jpg", f[0].thumb)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/Music/v4/ab/cover.jpg/1200x1200bb.jpg", f[0].full)
    }

    @Test fun openLibrary() {
        val f = CoverSearch.openLibrary("""{"numFound":2,"docs":[{"cover_i":8063264,"title":"The Hound of the Baskervilles"},{"title":"No cover"}]}""")
        assertEquals(listOf("https://covers.openlibrary.org/b/id/8063264-L.jpg?default=false"), f.map { it.full })
        assertTrue(CoverSearch.openLibrary("{}").isEmpty())
    }

    /** Picture searches put small pictures in the page itself. */
    @Test fun pictureInThePage() = runBlocking {
        assertEquals("abc", CoverSearch().picture("data:image/jpeg;base64,YWJj")?.decodeToString())
        assertEquals(null, CoverSearch().picture("blob:https://example.com/1"))
    }

    @Test fun query() {
        assertEquals("Dune Frank Herbert", CoverSearch.queryFor("Dune (Unabridged) [2007]", "Frank Herbert"))
        assertEquals("كليلة ودمنة", CoverSearch.queryFor("كليلة ودمنة", ""))
        assertEquals("(1984)", CoverSearch.queryFor("(1984)", ""))
    }
}
