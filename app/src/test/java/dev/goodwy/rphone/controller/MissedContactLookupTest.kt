package dev.goodwy.rphone.controller

import android.app.Application
import android.database.MatrixCursor
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[30,36],application=Application::class)
class MissedContactLookupTest {
    @Test fun ambiguousContactAndSuffixOnlyMatchRemainNumberOnly() {
        val context=ApplicationProvider.getApplicationContext<Application>()
        org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.READ_CONTACTS)
        val name = "Test Alexandru Butica"
        val number = "+40720000001"
        val first = arrayOf("1", "0720000001", number, name, "")
        var rows = listOf(first)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY,object:android.content.ContentProvider() {
            override fun onCreate()=true
            override fun getType(uri:android.net.Uri):String?=null
            override fun insert(uri:android.net.Uri,values:android.content.ContentValues?):android.net.Uri?=error("Read only")
            override fun delete(uri:android.net.Uri,selection:String?,selectionArgs:Array<out String>?)=error("Read only")
            override fun update(uri:android.net.Uri,values:android.content.ContentValues?,selection:String?,selectionArgs:Array<out String>?)=error("Read only")
            override fun query(uri:android.net.Uri,projection:Array<out String>?,selection:String?,
                selectionArgs:Array<out String>?,sortOrder:String?): android.database.Cursor {
                return MatrixCursor(requireNotNull(projection)).apply { rows.forEach { addRow(it) } }
            }
        })
        assertEquals(name,lookupMissedContact(context, "+40 720 000 001", null)?.name)
        assertNull(lookupMissedContact(context, "+40730000001", null))
        rows = listOf(first, first.copyOf().apply { this[0] = "2" })
        assertNull(lookupMissedContact(context, number, null))
        rows = emptyList()
        assertNull(lookupMissedContact(context, number, null))
    }
}
