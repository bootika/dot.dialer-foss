package dev.goodwy.rphone.view.screen

import android.accounts.Account
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import dev.goodwy.rphone.R
import dev.goodwy.rphone.controller.util.ContactUtils

/** Source metadata can be incomplete even when the underlying raw contact is valid. */
internal class ContactSourceDisplay(name: String?, type: String?) {
    private val account = if (!name.isNullOrBlank() && !type.isNullOrBlank()) Account(name, type) else null
    private val incomplete = account == null && (!name.isNullOrBlank() || !type.isNullOrBlank())

    @Composable
    fun label(friendly: Boolean = false): String = when {
        incomplete -> stringResource(R.string.label_unknown)
        friendly -> ContactUtils.getFriendlyAccountName(account)
        else -> ContactUtils.getAccountName(account)
    }

    @Composable
    fun supportingLabel(): String? = if (incomplete) null else label(friendly = true)

    @Composable
    fun icon(isPrivate: Boolean): ImageVector =
        if (incomplete && !isPrivate) Icons.Rounded.Android else ContactUtils.getAccountIcon(account, isPrivate)
}
