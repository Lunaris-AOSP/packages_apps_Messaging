/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.android.messaging.R

enum class MessagingSymbol(@DrawableRes val drawableRes: Int) {
    Add(R.drawable.ic_ms_add_24),
    Archive(R.drawable.ic_ms_archive_24),
    Back(R.drawable.ic_ms_arrow_back_24),
    Bell(R.drawable.ic_ms_notifications_24),
    Block(R.drawable.ic_ms_block_24),
    Bubbles(R.drawable.ic_ms_bubbles_24),
    Call(R.drawable.ic_ms_call_24),
    Camera(R.drawable.ic_ms_photo_camera_24),
    Chat(R.drawable.ic_ms_chat_24),
    Check(R.drawable.ic_ms_check_24),
    Close(R.drawable.ic_ms_close_24),
    Copy(R.drawable.ic_ms_content_copy_24),
    Delete(R.drawable.ic_ms_delete_24),
    Delivered(R.drawable.ic_ms_done_all_24),
    Document(R.drawable.ic_ms_description_24),
    Down(R.drawable.ic_ms_arrow_downward_24),
    Download(R.drawable.ic_ms_download_24),
    Error(R.drawable.ic_ms_error_24),
    FastPhoto(R.drawable.ic_ms_photo_spark_24),
    Forward(R.drawable.ic_ms_forward_24),
    Group(R.drawable.ic_ms_group_24),
    GroupAdd(R.drawable.ic_ms_group_add_24),
    Image(R.drawable.ic_ms_image_24),
    Info(R.drawable.ic_ms_info_24),
    Keyboard(R.drawable.ic_ms_keyboard_24),
    Keypad(R.drawable.ic_ms_dialpad_24),
    MarkUnread(R.drawable.ic_ms_mark_chat_unread_24),
    Mic(R.drawable.ic_ms_mic_24),
    More(R.drawable.ic_ms_more_vert_24),
    Pause(R.drawable.ic_ms_pause_24),
    Person(R.drawable.ic_ms_person_24),
    PersonAdd(R.drawable.ic_ms_person_add_24),
    Pin(R.drawable.ic_ms_pin_24),
    Play(R.drawable.ic_ms_play_arrow_24),
    Save(R.drawable.ic_ms_save_24),
    Search(R.drawable.ic_ms_search_24),
    Send(R.drawable.ic_ms_send_24),
    Settings(R.drawable.ic_ms_settings_24),
    Share(R.drawable.ic_ms_share_24),
    Sim(R.drawable.ic_ms_sim_card_24),
    Sound(R.drawable.ic_ms_volume_up_24),
    Subject(R.drawable.ic_ms_subject_24),
    TextSize(R.drawable.ic_ms_format_size_24),
    Timer(R.drawable.ic_ms_timer_24),
    Unarchive(R.drawable.ic_ms_unarchive_24),
    Unpin(R.drawable.ic_ms_unpin_24),
    Video(R.drawable.ic_ms_videocam_24),
    Work(R.drawable.ic_ms_work_24),
}

@Composable
fun Symbol(
    symbol: MessagingSymbol,
    description: String? = null,
    modifier: Modifier = Modifier.size(24.dp),
) {
    Icon(painterResource(symbol.drawableRes), description, modifier)
}
