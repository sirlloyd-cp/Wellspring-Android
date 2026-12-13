package com.lloyd.wellspring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.lloyd.wellspring.data.BookmarkSync
import com.lloyd.wellspring.data.BookmarkSyncStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookmarkSyncScreen(sync: BookmarkSync, onBack: () -> Unit) {
    val account by sync.account.collectAsState()
    val status by sync.status.collectAsState(BookmarkSyncStatus.CONNECTING)
    val deletionPending by sync.deletionPending.collectAsState(false)
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var deletionPassword by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    val user = account

    fun runAction(action: suspend () -> Int?) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                message = action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = when (error) {
                    is FirebaseNetworkException -> R.string.bookmark_sync_network_error
                    is FirebaseTooManyRequestsException -> R.string.bookmark_sync_rate_limited
                    is FirebaseAuthWeakPasswordException -> R.string.bookmark_sync_weak_password
                    is FirebaseAuthInvalidCredentialsException -> R.string.bookmark_sync_bad_credentials
                    is FirebaseAuthUserCollisionException -> R.string.bookmark_sync_existing_account
                    else -> R.string.bookmark_sync_action_failed
                }
            } finally {
                busy = false
            }
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.bookmark_sync_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.verse_context_back))
                }
            }
        )
    }) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.bookmark_sync_intro))

            if (user == null) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(stringResource(R.string.bookmark_sync_email)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                )
                SyncPasswordField(password, { password = it }, enabled = !busy)
                val canSignIn = !busy && email.isNotBlank() && password.isNotEmpty()
                Button(
                    enabled = canSignIn,
                    onClick = {
                        runAction {
                            sync.signIn(email.trim(), password)
                            password = ""
                            null
                        }
                    }
                ) { Text(stringResource(R.string.bookmark_sync_sign_in)) }
                TextButton(
                    enabled = canSignIn,
                    onClick = {
                        runAction {
                            sync.createAccount(email.trim(), password)
                            password = ""
                            R.string.bookmark_sync_verification_sent
                        }
                    }
                ) { Text(stringResource(R.string.bookmark_sync_create)) }
                TextButton(
                    enabled = !busy && email.isNotBlank(),
                    onClick = {
                        runAction {
                            sync.resetPassword(email.trim())
                            R.string.bookmark_sync_reset_sent
                        }
                    }
                ) { Text(stringResource(R.string.bookmark_sync_reset)) }
            } else {
                Text(user.email, style = MaterialTheme.typography.titleMedium)
                if (deletionPending) {
                    Text(stringResource(R.string.bookmark_sync_delete_pending))
                } else if (user.verified) {
                    Text(stringResource(when (status) {
                        BookmarkSyncStatus.CONNECTING -> R.string.bookmark_sync_connecting
                        BookmarkSyncStatus.SYNCING -> R.string.bookmark_sync_uploading
                        BookmarkSyncStatus.UP_TO_DATE -> R.string.bookmark_sync_up_to_date
                        BookmarkSyncStatus.OFFLINE -> R.string.bookmark_sync_offline
                        BookmarkSyncStatus.ERROR -> R.string.bookmark_sync_retrying
                    }))
                } else {
                    Text(stringResource(R.string.bookmark_sync_verify_intro))
                    Button(enabled = !busy, onClick = {
                        runAction {
                            if (sync.checkVerification()) null else R.string.bookmark_sync_verify_pending
                        }
                    }) { Text(stringResource(R.string.bookmark_sync_verified)) }
                    TextButton(enabled = !busy, onClick = {
                        runAction {
                            sync.resendVerification()
                            R.string.bookmark_sync_verification_sent
                        }
                    }) { Text(stringResource(R.string.bookmark_sync_resend)) }
                }
                TextButton(enabled = !busy, onClick = {
                    password = ""
                    message = null
                    sync.signOut()
                }) { Text(stringResource(R.string.bookmark_sync_sign_out)) }
                TextButton(enabled = !busy, onClick = { showDeleteDialog = true }) {
                    Text(stringResource(R.string.bookmark_sync_delete), color = MaterialTheme.colorScheme.error)
                }
            }
            if (busy) Text(stringResource(R.string.bookmark_sync_working))
            message?.let { Text(stringResource(it)) }
        }
    }

    if (showDeleteDialog) {
        fun dismiss() {
            showDeleteDialog = false
            deletionPassword = ""
        }
        AlertDialog(
            onDismissRequest = ::dismiss,
            title = { Text(stringResource(R.string.bookmark_sync_delete)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.bookmark_sync_delete_intro))
                    SyncPasswordField(deletionPassword, { deletionPassword = it }, enabled = true)
                }
            },
            confirmButton = {
                TextButton(enabled = deletionPassword.isNotEmpty(), onClick = {
                    val confirmedPassword = deletionPassword
                    dismiss()
                    runAction {
                        sync.deleteAccount(confirmedPassword)
                        R.string.bookmark_sync_deleted
                    }
                }) { Text(stringResource(R.string.bookmark_sync_delete)) }
            },
            dismissButton = {
                TextButton(onClick = ::dismiss) { Text(stringResource(android.R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun SyncPasswordField(value: String, onValueChange: (String) -> Unit, enabled: Boolean) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(R.string.bookmark_sync_password)) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        singleLine = true,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    )
}
