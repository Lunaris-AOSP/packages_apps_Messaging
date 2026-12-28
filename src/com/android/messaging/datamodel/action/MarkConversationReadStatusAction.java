/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.datamodel.action;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.os.Bundle;
import android.os.Parcel;
import android.os.Parcelable;
import android.text.TextUtils;

import androidx.annotation.NonNull;

import com.android.messaging.Factory;
import com.android.messaging.datamodel.BugleDatabaseOperations;
import com.android.messaging.datamodel.BugleNotifications;
import com.android.messaging.datamodel.DataModel;
import com.android.messaging.datamodel.DatabaseHelper;
import com.android.messaging.datamodel.DatabaseHelper.ConversationColumns;
import com.android.messaging.datamodel.DatabaseHelper.MessageColumns;
import com.android.messaging.datamodel.DatabaseWrapper;
import com.android.messaging.datamodel.MessagingContentProvider;
import com.android.messaging.sms.MmsUtils;
import com.android.messaging.util.PhoneUtils;
import com.android.messaging.widget.WidgetConversationProvider;

import java.util.ArrayList;

public class MarkConversationReadStatusAction extends Action implements Parcelable {
    private static final int MODE_MARK_UNREAD = 1;
    private static final int MODE_MARK_ALL_READ = 2;

    private static final String KEY_MODE = "mode";
    private static final String KEY_CONVERSATION_ID = "conversation_id";
    private static final String KEY_UNREAD_CONVERSATION_IDS = "unread_conversation_ids";

    public static void markAsUnread(final String conversationId) {
        if (TextUtils.isEmpty(conversationId)) {
            return;
        }
        new MarkConversationReadStatusAction(MODE_MARK_UNREAD, conversationId).start();
    }

    public static void markAllAsRead() {
        new MarkConversationReadStatusAction(MODE_MARK_ALL_READ, null).start();
    }

    private MarkConversationReadStatusAction(final int mode, final String conversationId) {
        actionParameters.putInt(KEY_MODE, mode);
        if (conversationId != null) {
            actionParameters.putString(KEY_CONVERSATION_ID, conversationId);
        }
    }

    @Override
    protected Object executeAction() {
        final int mode = actionParameters.getInt(KEY_MODE);
        final DatabaseWrapper db = DataModel.get().getDatabase();
        if (mode == MODE_MARK_UNREAD) {
            markConversationUnread(db, actionParameters.getString(KEY_CONVERSATION_ID));
        } else if (mode == MODE_MARK_ALL_READ) {
            markAllConversationsRead(db);
        }
        return null;
    }

    private static void markConversationUnread(final DatabaseWrapper db,
            final String conversationId) {
        if (TextUtils.isEmpty(conversationId)) {
            return;
        }
        String latestMessageId = null;
        try (Cursor cursor = db.query(
                DatabaseHelper.CONVERSATIONS_TABLE,
                new String[] { ConversationColumns.LATEST_MESSAGE_ID },
                ConversationColumns._ID + "=?",
                new String[] { conversationId },
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                latestMessageId = cursor.getString(0);
            }
        }
        if (TextUtils.isEmpty(latestMessageId)) {
            return;
        }
        db.beginTransaction();
        try {
            final ContentValues values = new ContentValues();
            values.put(MessageColumns.READ, 0);
            values.put(MessageColumns.SEEN, 1);
            final int updated = db.update(
                    DatabaseHelper.MESSAGES_TABLE,
                    values,
                    MessageColumns._ID + "=?",
                    new String[] { latestMessageId });
            if (updated > 0) {
                MessagingContentProvider.notifyMessagesChanged(conversationId);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private void markAllConversationsRead(final DatabaseWrapper db) {
        final ArrayList<String> unreadConversationIds = new ArrayList<>();
        try (Cursor cursor = db.rawQuery(
                "SELECT DISTINCT " + MessageColumns.CONVERSATION_ID
                        + " FROM " + DatabaseHelper.MESSAGES_TABLE
                        + " WHERE " + MessageColumns.READ + " != 1 OR "
                        + MessageColumns.SEEN + " != 1",
                null)) {
            while (cursor != null && cursor.moveToNext()) {
                unreadConversationIds.add(cursor.getString(0));
            }
        }
        if (unreadConversationIds.isEmpty()) {
            return;
        }

        int updated;
        db.beginTransaction();
        try {
            final ContentValues values = new ContentValues();
            values.put(MessageColumns.READ, 1);
            values.put(MessageColumns.SEEN, 1);
            updated = db.update(
                    DatabaseHelper.MESSAGES_TABLE,
                    values,
                    MessageColumns.READ + " != 1 OR " + MessageColumns.SEEN + " != 1",
                    null);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }

        if (updated > 0) {
            final Context context = Factory.get().getApplicationContext();
            final ContentResolver cr = context.getContentResolver();
            for (final String conversationId : unreadConversationIds) {
                cr.notifyChange(
                        MessagingContentProvider.buildConversationMessagesUri(conversationId),
                        null);
            }
            MessagingContentProvider.notifyConversationListChanged();
            WidgetConversationProvider.notifyMessagesChanged(context, null);
        }
        BugleNotifications.update(false, BugleNotifications.UPDATE_ALL);

        if (PhoneUtils.getDefault().isDefaultSmsApp()) {
            actionParameters.putStringArrayList(
                    KEY_UNREAD_CONVERSATION_IDS, unreadConversationIds);
            requestBackgroundWork();
        }
    }

    @Override
    protected Bundle doBackgroundWork() {
        final ArrayList<String> conversationIds =
                actionParameters.getStringArrayList(KEY_UNREAD_CONVERSATION_IDS);
        if (conversationIds == null || conversationIds.isEmpty()
                || !PhoneUtils.getDefault().isDefaultSmsApp()) {
            return null;
        }
        final DatabaseWrapper db = DataModel.get().getDatabase();
        for (final String conversationId : conversationIds) {
            final long threadId = BugleDatabaseOperations.getThreadId(db, conversationId);
            if (threadId != -1) {
                MmsUtils.updateSmsReadStatus(threadId, Long.MAX_VALUE);
            }
        }
        return null;
    }

    private MarkConversationReadStatusAction(final Parcel in) {
        super(in);
    }

    public static final Parcelable.Creator<MarkConversationReadStatusAction> CREATOR =
            new Parcelable.Creator<>() {
                @Override
                public MarkConversationReadStatusAction createFromParcel(final Parcel in) {
                    return new MarkConversationReadStatusAction(in);
                }

                @Override
                public MarkConversationReadStatusAction[] newArray(final int size) {
                    return new MarkConversationReadStatusAction[size];
                }
            };

    @Override
    public void writeToParcel(@NonNull final Parcel parcel, final int flags) {
        writeActionToParcel(parcel, flags);
    }
}
