package dev.goodwy.rphone.modal.repository

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = Application::class)
class ContactDuplicatePermissionTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private lateinit var repo: ContactsRepository
    private var queries = 0
    private var duringDataQuery: () -> Unit = {}

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, object : ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri): String? = null
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun delete(uri: Uri, where: String?, args: Array<out String>?) = 0
            override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<out String>?) = 0
            override fun query(uri: Uri, projection: Array<out String>?, where: String?, args: Array<out String>?, sort: String?): Cursor {
                queries++
                val columns = projection.orEmpty()
                val cursor = MatrixCursor(Array(columns.size) { columns[it] })
                if (uri == ContactsContract.Data.CONTENT_URI) {
                    duringDataQuery()
                    for (id in listOf("101", "202")) {
                        cursor.addRow(columns.map {
                            when (it) {
                                ContactsContract.Data.CONTACT_ID -> id
                                ContactsContract.Data.DISPLAY_NAME_PRIMARY -> "Test contact $id"
                                ContactsContract.Data.MIMETYPE -> ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                                ContactsContract.Data.DATA1 -> "+442079460018"
                                ContactsContract.Data.STARRED -> 0
                                else -> null
                            }
                        })
                    }
                }
                return cursor
            }
        })
        repo = ContactsRepository(app, ContactEditPersistenceAuditTest.MemoryPrivateDao())
    }

    @Test
    fun missingPermissionDoesNotQueryProvider() = runTest {
        shadowOf(app).denyPermissions(Manifest.permission.READ_CONTACTS)
        assertNotNull(runCatching { repo.findDuplicates() }.exceptionOrNull() as? SecurityException)
        assertEquals(0, queries)
    }

    @Test
    fun permissionRevokedDuringReadDiscardsProviderResults() = runTest {
        duringDataQuery = { shadowOf(app).denyPermissions(Manifest.permission.READ_CONTACTS) }
        assertNotNull(runCatching { repo.findDuplicates() }.exceptionOrNull() as? SecurityException)
        assertEquals(3, queries)
    }

    @Test
    fun providerRejectionDoesNotBecomeEmptyScan() = runTest {
        duringDataQuery = { throw SecurityException("Contacts access revoked") }
        assertNotNull(runCatching { repo.findDuplicates() }.exceptionOrNull() as? SecurityException)
    }

    @Test
    fun grantedPermissionFindsDuplicateGroup() = runTest {
        assertEquals(setOf("101", "202"), repo.findDuplicates().single().map { it.id }.toSet())
    }
}
