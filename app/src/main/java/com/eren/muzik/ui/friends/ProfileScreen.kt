package com.eren.muzik.ui.friends

import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import androidx.compose.runtime.mutableIntStateOf
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.friends.Friend
import com.eren.muzik.friends.NearFriends
import com.eren.muzik.friends.Profile
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.settings.Section
import com.eren.muzik.ui.settings.SwitchItem
import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Kişinin yuvarlak resmi; fotoğrafı yoksa renginde adının ilk harfi. */
@Composable
internal fun Avatar(name: String, color: Int, photo: File?, turn: Int, size: Dp, modifier: Modifier = Modifier) {
    val image by produceState<ImageBitmap?>(null, photo, turn) { value = photo?.let { file -> withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path)?.asImageBitmap() } } }
    Box(modifier.size(size).clip(CircleShape).background(Color(color)), Alignment.Center) {
        Text(name.trim().take(1).uppercase(java.util.Locale.forLanguageTag("tr")), color = BrandInk, fontSize = (size.value * 0.44f).sp, fontWeight = FontWeight.ExtraBold)
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@Composable
internal fun Avatar(friend: Friend, viewModel: FriendsViewModel, size: Dp, modifier: Modifier = Modifier) {
    val turn by viewModel.book.photos.collectAsStateWithLifecycle()
    Avatar(friend.name, friend.color, viewModel.book.photo(friend.id), turn, size, modifier)
}

@Composable
internal fun MyAvatar(viewModel: FriendsViewModel, size: Dp, modifier: Modifier = Modifier) {
    val profile by viewModel.book.profile.collectAsStateWithLifecycle()
    val turn by viewModel.book.photos.collectAsStateWithLifecycle()
    Avatar(profile?.name?.ifBlank { null } ?: viewModel.shownName(), profile?.color ?: Profile.COLORS[0], viewModel.book.myPhoto(), turn, size, modifier)
}

/** Ayarların başındaki kart. */
@Composable
internal fun ProfileCard(onOpen: () -> Unit, viewModel: FriendsViewModel = viewModel()) {
    val profile by viewModel.book.profile.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth().padding(16.dp, 8.dp).clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.10f)).clickable(role = Role.Button, onClick = onOpen).padding(14.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        MyAvatar(viewModel, 54.dp)
        Column(Modifier.weight(1f)) {
            Text(profile?.name?.ifBlank { null } ?: stringResource(R.string.profile_make), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.profile_detail), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(painterResource(R.drawable.ic_forward), null, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Ad, fotoğraf, renk ve arkadaşlar. Hesap yoktur; hepsi telefonda durur. */
@Composable
fun ProfileScreen(onBack: () -> Unit, onTogether: () -> Unit, viewModel: FriendsViewModel = viewModel()) = PageColumn(stringResource(R.string.profile_title), onBack) {
    val profile = viewModel.book.profile.collectAsStateWithLifecycle().value ?: return@PageColumn
    val turn by viewModel.book.photos.collectAsStateWithLifecycle()
    val friends by viewModel.book.friends.collectAsStateWithLifecycle()
    val visible by viewModel.visible.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { it?.let(viewModel::usePhoto) }
    var name by rememberSaveable(profile.id) { mutableStateOf(profile.name) }
    LaunchedEffect(name) { if (name.trim() != profile.name) viewModel.book.rename(name) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        val change = stringResource(R.string.profile_photo)
        MyAvatar(viewModel, 128.dp, Modifier.clip(CircleShape).clickable(role = Role.Button) { pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }.semantics { contentDescription = change })
        Row {
            TextButton({ pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }) { Text(change) }
            // Dosya her değişmede yeniden bakılır.
            if (remember(turn) { viewModel.book.myPhoto().exists() }) TextButton({ viewModel.book.setPhoto(null) }) { Text(stringResource(R.string.profile_photo_remove)) }
        }
        OutlinedTextField(
            name, { name = it.take(24) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.profile_name)) }, placeholder = { Text(viewModel.shownName()) }, singleLine = true, shape = RoundedCornerShape(24.dp),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { focus.clearFocus() },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            val label = stringResource(R.string.profile_color)
            Profile.COLORS.forEachIndexed { i, color ->
                val on = color == profile.color
                Box(Modifier.size(46.dp).selectable(on, role = Role.RadioButton) { viewModel.book.paint(color) }.semantics { contentDescription = "$label ${i + 1}" }, Alignment.Center) {
                    Box(Modifier.size(38.dp).then(if (on) Modifier.border(2.5.dp, Color.White, CircleShape) else Modifier).padding(5.dp).background(Color(color), CircleShape))
                }
            }
        }
        Text(stringResource(R.string.profile_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
    Section(stringResource(R.string.friends_title)) {
        SwitchItem(stringResource(R.string.friends_visible), stringResource(R.string.friends_visible_note), visible, viewModel::setVisible)
    }
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(6.dp)) {
        FindFriends(viewModel)
        if (friends.isEmpty()) Text(stringResource(R.string.friends_none), Modifier.padding(6.dp, 4.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        friends.forEach { friend ->
            Row(Modifier.fillMaxWidth().padding(6.dp, 4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Avatar(friend, viewModel, 46.dp)
                Text(friend.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconAction(R.drawable.ic_close, stringResource(R.string.friends_forget, friend.name), { viewModel.book.forget(friend.id) }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Button(onTogether, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 54.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Solid, OnSolid)) {
            Text(stringResource(R.string.together_title), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Bluetooth izni yoksa ya da kapalıysa neden gerektiğini söyler. */
@Composable
internal fun FindFriends(viewModel: FriendsViewModel) {
    val friends by viewModel.book.friends.collectAsStateWithLifecycle()
    var asked by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { asked++ }
    val allowed = remember(asked) { viewModel.nearby.allowed }
    if (friends.isEmpty() || !viewModel.nearby.supported) return
    if (!allowed) Column(Modifier.padding(vertical = 6.dp), Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.friends_permission), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button({ ask.launch(NearFriends.PERMISSIONS) }, Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Color.White.copy(alpha = 0.16f), Color.White)) {
            Text(stringResource(R.string.friends_find))
        }
    } else if (!viewModel.nearby.on) Text(stringResource(R.string.friends_bluetooth), Modifier.padding(6.dp), MaterialTheme.colorScheme.onSurfaceVariant)
}
