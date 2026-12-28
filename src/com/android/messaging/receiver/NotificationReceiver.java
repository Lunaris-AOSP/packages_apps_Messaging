/*
 * Copyright (C) 2015 The Android Open Source Project
 * Copyright (C) 2025 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.messaging.receiver;

import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.text.TextUtils;

import androidx.core.app.RemoteInput;

import com.android.messaging.datamodel.BugleNotifications;
import com.android.messaging.datamodel.action.InsertNewMessageAction;
import com.android.messaging.datamodel.action.MarkAsReadAction;
import com.android.messaging.datamodel.action.MarkAsSeenAction;
import com.android.messaging.datamodel.data.MessageData;
import com.android.messaging.ui.UIIntents;
import com.android.messaging.util.ConversationIdSet;
import com.android.messaging.util.LogUtil;

// NotificationReceiver is used to handle notification actions (dismiss, mark as read, inline
// reply, copy OTP) directly in the background without launching an activity.
public class NotificationReceiver extends BroadcastReceiver {
    // Logging
    public static final String TAG = LogUtil.BUGLE_TAG;

    @Override
    public void onReceive(final Context context, final Intent intent) {
        LogUtil.v(TAG, "NotificationReceiver.onReceive: intent " + intent);
        final String action = intent.getAction();
        if (UIIntents.ACTION_RESET_NOTIFICATIONS.equals(action)) {
            final String conversationIdSetString =
                    intent.getStringExtra(UIIntents.UI_INTENT_EXTRA_CONVERSATION_ID_SET);
            if (conversationIdSetString == null) {
                BugleNotifications.markAllMessagesAsSeen();
            } else {
                for (final String conversationId :
                        ConversationIdSet.createSet(conversationIdSetString)) {
                    MarkAsSeenAction.markAsSeen(conversationId);
                    BugleNotifications.resetLastMessageDing(conversationId);
                }
            }
        } else if (UIIntents.ACTION_MARK_AS_READ.equals(action)) {
            final String conversationId =
                    intent.getStringExtra(UIIntents.UI_INTENT_EXTRA_CONVERSATION_ID);
            if (!TextUtils.isEmpty(conversationId)) {
                MarkAsReadAction.markAsRead(conversationId);
                BugleNotifications.resetLastMessageDing(conversationId);
            }
        } else if (UIIntents.ACTION_COPY_OTP.equals(action)) {
            final String otpCode = intent.getStringExtra(UIIntents.UI_INTENT_EXTRA_OTP_CODE);
            final String conversationId =
                    intent.getStringExtra(UIIntents.UI_INTENT_EXTRA_CONVERSATION_ID);
            if (!TextUtils.isEmpty(otpCode)) {
                final ClipboardManager clipboard =
                        context.getSystemService(ClipboardManager.class);
                if (clipboard != null) {
                    final ClipData clip = ClipData.newPlainText("OTP", otpCode);
                    final PersistableBundle extras = new PersistableBundle();
                    extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
                    clip.getDescription().setExtras(extras);
                    clipboard.setPrimaryClip(clip);
                }
            }
            if (!TextUtils.isEmpty(conversationId)) {
                MarkAsReadAction.markAsRead(conversationId);
                BugleNotifications.resetLastMessageDing(conversationId);
            }
        } else if (UIIntents.ACTION_INLINE_REPLY.equals(action)) {
            final String conversationId =
                    intent.getStringExtra(UIIntents.UI_INTENT_EXTRA_CONVERSATION_ID);
            final String selfId = intent.getStringExtra(UIIntents.UI_INTENT_EXTRA_SELF_ID);
            final boolean requiresMms =
                    intent.getBooleanExtra(UIIntents.UI_INTENT_EXTRA_REQUIRES_MMS, false);
            final Bundle remoteInput = RemoteInput.getResultsFromIntent(intent);
            final CharSequence replyChars =
                    remoteInput != null ? remoteInput.getCharSequence(Intent.EXTRA_TEXT) : null;
            final String replyText = replyChars != null ? replyChars.toString().trim() : null;
            if (!TextUtils.isEmpty(conversationId) && !TextUtils.isEmpty(replyText)) {
                final MessageData messageData = requiresMms
                        ? MessageData.createDraftMmsMessage(
                                conversationId, selfId, replyText, null)
                        : MessageData.createDraftSmsMessage(conversationId, selfId, replyText);
                InsertNewMessageAction.insertNewMessage(messageData);
                MarkAsReadAction.markAsRead(conversationId);
                BugleNotifications.resetLastMessageDing(conversationId);
            }
        }
    }
}
