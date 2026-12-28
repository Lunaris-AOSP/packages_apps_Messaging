/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.datamodel.action;

import android.os.Parcel;
import android.os.Parcelable;
import android.text.TextUtils;

import androidx.annotation.NonNull;

import com.android.messaging.datamodel.BugleDatabaseOperations;
import com.android.messaging.datamodel.DataModel;
import com.android.messaging.datamodel.DatabaseWrapper;
import com.android.messaging.datamodel.MessagingContentProvider;
import com.android.messaging.util.Assert;

public class UpdateConversationPinnedAction extends Action {

    public static void pinConversation(final String conversationId) {
        new UpdateConversationPinnedAction(conversationId, true).start();
    }

    public static void unpinConversation(final String conversationId) {
        new UpdateConversationPinnedAction(conversationId, false).start();
    }

    private static final String KEY_CONVERSATION_ID = "conversation_id";
    private static final String KEY_IS_PINNED = "is_pinned";

    protected UpdateConversationPinnedAction(final String conversationId, final boolean pinned) {
        Assert.isTrue(!TextUtils.isEmpty(conversationId));
        actionParameters.putString(KEY_CONVERSATION_ID, conversationId);
        actionParameters.putBoolean(KEY_IS_PINNED, pinned);
    }

    @Override
    protected Object executeAction() {
        final String conversationId = actionParameters.getString(KEY_CONVERSATION_ID);
        final boolean pinned = actionParameters.getBoolean(KEY_IS_PINNED);

        final DatabaseWrapper db = DataModel.get().getDatabase();
        db.beginTransaction();
        try {
            BugleDatabaseOperations.updateConversationPinnedInTransaction(
                    db, conversationId, pinned);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }

        MessagingContentProvider.notifyConversationListChanged();
        MessagingContentProvider.notifyConversationMetadataChanged(conversationId);
        return null;
    }

    protected UpdateConversationPinnedAction(final Parcel in) {
        super(in);
    }

    public static final Parcelable.Creator<UpdateConversationPinnedAction> CREATOR =
            new Parcelable.Creator<>() {
                @Override
                public UpdateConversationPinnedAction createFromParcel(final Parcel in) {
                    return new UpdateConversationPinnedAction(in);
                }

                @Override
                public UpdateConversationPinnedAction[] newArray(final int size) {
                    return new UpdateConversationPinnedAction[size];
                }
            };

    @Override
    public void writeToParcel(@NonNull final Parcel parcel, final int flags) {
        writeActionToParcel(parcel, flags);
    }
}
