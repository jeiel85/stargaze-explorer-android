package io.stargaze.explorer.data.photo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class JournalPhotoStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `stock picture keys of earlier builds are not photos`() {
        assertFalse(JournalPhotoStore.isStoredPhotoName("sim_nebula"))
        assertFalse(JournalPhotoStore.isStoredPhotoName("sim_galaxy"))
        assertFalse(JournalPhotoStore.isStoredPhotoName(null))
        assertNull(JournalPhotoStore.resolve(temp.root, "sim_nebula"))
    }

    @Test
    fun `names that could leave the photo directory are rejected`() {
        assertFalse(JournalPhotoStore.isStoredPhotoName("../databases/star_guide_database.jpg"))
        assertFalse(JournalPhotoStore.isStoredPhotoName("a/b.jpg"))
        assertFalse(JournalPhotoStore.isStoredPhotoName("https://example.com/a.jpg"))
    }

    @Test
    fun `new files get unique names inside the photo directory`() {
        val first = JournalPhotoStore.newFile(temp.root)
        val second = JournalPhotoStore.newFile(temp.root)

        assertNotEquals(first.name, second.name)
        assertTrue(JournalPhotoStore.isStoredPhotoName(first.name))
        assertEquals(JournalPhotoStore.directory(temp.root), first.parentFile)
        assertTrue(first.parentFile!!.isDirectory)
    }

    @Test
    fun `resolve returns only files that exist and have content`() {
        val file = JournalPhotoStore.newFile(temp.root)
        assertNull(JournalPhotoStore.resolve(temp.root, file.name)) // not written yet

        file.createNewFile()
        assertNull(JournalPhotoStore.resolve(temp.root, file.name)) // empty capture

        file.writeBytes(byteArrayOf(1, 2, 3))
        assertEquals(file, JournalPhotoStore.resolve(temp.root, file.name))
    }

    @Test
    fun `delete removes the stored file and ignores other values`() {
        val file = JournalPhotoStore.newFile(temp.root)
        file.writeBytes(byteArrayOf(1))
        val outside = File(temp.root, "keep.txt").apply { writeText("x") }

        JournalPhotoStore.delete(temp.root, "sim_nebula")
        JournalPhotoStore.delete(temp.root, "../keep.txt")
        JournalPhotoStore.delete(temp.root, null)
        assertTrue(file.exists())
        assertTrue(outside.exists())

        JournalPhotoStore.delete(temp.root, file.name)
        assertFalse(file.exists())
    }
}
