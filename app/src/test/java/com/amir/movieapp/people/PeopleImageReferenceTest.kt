package com.amir.movieapp.people

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeopleImageReferenceTest {
    @Test
    fun extractsCommonsFilenameFromSpecialFilePathWithEncodedCharacters() {
        assertEquals(
            "Leonardo DiCaprio 2014.jpg",
            PeopleRepository.commonsFileTitleForTest(
                "http://commons.wikimedia.org/wiki/Special:FilePath/Leonardo_DiCaprio%202014.jpg?width=500"
            )
        )
    }

    @Test
    fun extractsCommonsFilenameFromFileDescriptionPage() {
        assertEquals(
            "Actor portrait + press.jpg",
            PeopleRepository.commonsFileTitleForTest(
                "https://commons.wikimedia.org/wiki/File:Actor_portrait_%2B_press.jpg"
            )
        )
    }

    @Test
    fun acceptsLiteralCommonsFileTitle() {
        assertEquals(
            "Example image.jpg",
            PeopleRepository.commonsFileTitleForTest("File:Example_image.jpg")
        )
    }

    @Test
    fun rewritesPageImagesThumbHostToCoilFriendlyUploadHost() {
        assertEquals(
            "https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/Actor.jpg/480px-Actor.jpg",
            PeopleRepository.normalizeWikimediaImageUrl(
                "https://thumb.wikimedia.org/wikipedia/commons/thumb/a/ab/Actor.jpg/480px-Actor.jpg?utm_source=en.wikipedia.org&utm_campaign=api"
            )
        )
    }

    @Test
    fun normalizesWikimediaHostsCaseInsensitively() {
        assertEquals(
            "https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/Actor.jpg/480px-Actor.jpg",
            PeopleRepository.normalizeWikimediaImageUrl(
                "HTTPS://THUMB.WIKIMEDIA.ORG/wikipedia/commons/thumb/a/ab/Actor.jpg/480px-Actor.jpg"
            )
        )
    }

    @Test
    fun canonicalizesLegacyHttpUploadImageUrls() {
        assertEquals(
            "https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/Actor.jpg/480px-Actor.jpg",
            PeopleRepository.normalizeWikimediaImageUrl(
                "http://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/Actor.jpg/480px-Actor.jpg"
            )
        )
    }

    @Test
    fun rejectsExternalAndNonImageHosts() {
        assertNull(PeopleRepository.normalizeWikimediaImageUrl("https://example.com/actor.jpg"))
        assertNull(PeopleRepository.normalizeWikimediaImageUrl("http://thumb.wikimedia.org.evil.example/actor.jpg"))
    }

    @Test
    fun rejectsNonCommonsImageUrls() {
        assertNull(PeopleRepository.commonsFileTitleForTest("https://example.com/image.jpg"))
        assertNull(PeopleRepository.commonsFileTitleForTest(""))
    }
}
