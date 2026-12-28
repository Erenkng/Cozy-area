package com.eren.muzik.ui.friends

import androidx.core.graphics.scale
import android.app.Application
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.friends.Friend
import com.eren.muzik.share.ShareMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

class FriendsViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    val book = container.friendBook
    val nearby = container.nearFriends
    val meeting = container.shareMeeting
    val pc = container.pcLink
    val pcVisible: StateFlow<Boolean> = container.settings.pcLink.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val visible: StateFlow<Boolean> = container.settings.nearFriends.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setVisible(value: Boolean) {
        viewModelScope.launch { container.settings.setNearFriends(value) }
    }

    fun setPcVisible(value: Boolean) {
        viewModelScope.launch { container.settings.setPcLink(value) }
    }

    fun shownName() = book.shownName()

    fun call(friend: Friend) = nearby.call(friend)

    /** Ortasından kare kesilir ve küçültülür; karşıya da bu gider. */
    fun usePhoto(uri: Uri) {
        viewModelScope.launch {
            val jpeg = withContext(Dispatchers.IO) {
                try {
                    val picture = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getApplication<Application>().contentResolver, uri)) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val least = minOf(info.size.width, info.size.height)
                        decoder.setTargetSampleSize((least / SIDE).coerceAtLeast(1))
                    }
                    val least = minOf(picture.width, picture.height)
                    val square = Bitmap.createBitmap(picture, (picture.width - least) / 2, (picture.height - least) / 2, least, least)
                    val small = square.scale(SIDE, SIDE)
                    generateSequence(88) { it - 12 }.takeWhile { it > 20 }.map { quality -> ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray() }
                        .firstOrNull { it.size <= ShareMessage.Card.MOST_PHOTO }
                } catch (_: IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
            }
            if (jpeg != null) book.setPhoto(jpeg)
        }
    }

    private companion object {
        const val SIDE = 320
    }
}
