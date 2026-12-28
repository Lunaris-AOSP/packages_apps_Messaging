/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.datamodel.action;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Parcel;
import android.os.Parcelable;
import android.text.TextUtils;

import androidx.annotation.NonNull;

import com.android.messaging.Factory;
import com.android.messaging.R;
import com.android.messaging.datamodel.BugleDatabaseOperations;
import com.android.messaging.datamodel.DataModel;
import com.android.messaging.datamodel.DatabaseHelper;
import com.android.messaging.datamodel.DatabaseHelper.MessageColumns;
import com.android.messaging.datamodel.DatabaseHelper.PartColumns;
import com.android.messaging.datamodel.DatabaseWrapper;
import com.android.messaging.datamodel.MessagingContentProvider;
import com.android.messaging.datamodel.data.MessageData;
import com.android.messaging.sms.MmsUtils;
import com.android.messaging.util.BuglePrefs;
import com.android.messaging.util.BuglePrefsKeys;
import com.android.messaging.util.LogUtil;
import com.android.messaging.util.OtpDetector;
import com.android.messaging.util.PhoneUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Background action that deletes incoming SMS one-time verification codes older than 24 hours
 * when the user has enabled the auto-delete OTPs setting.
 */
public class AutoDeleteOtpAction extends Action implements Parcelable {
    private static final String TAG = LogUtil.BUGLE_DATAMODEL_TAG;

    private static final long OTP_RETENTION_MS = TimeUnit.HOURS.toMillis(24);
    private static final long CLEANUP_INTERVAL_MS = TimeUnit.HOURS.toMillis(1);
    private static final String KEY_FORCE = "force";

    public static void cleanupIfDue() {
        if (!isEnabled()) {
            return;
        }
        final long lastRun = BuglePrefs.getApplicationPrefs().getLong(
                BuglePrefsKeys.LAST_OTP_CLEANUP_TIME,
                BuglePrefsKeys.LAST_OTP_CLEANUP_TIME_DEFAULT);
        if (System.currentTimeMillis() - lastRun < CLEANUP_INTERVAL_MS) {
            return;
        }
        new AutoDeleteOtpAction(false).start();
    }

    public static void cleanupNow() {
        if (!isEnabled()) {
            return;
        }
        new AutoDeleteOtpAction(true).start();
    }

    private static boolean isEnabled() {
        final Context context = Factory.get().getApplicationContext();
        final String key = context.getString(R.string.auto_delete_otps_key);
        final boolean defaultValue =
                context.getResources().getBoolean(R.bool.auto_delete_otps_default);
        return BuglePrefs.getApplicationPrefs().getBoolean(key, defaultValue);
    }

    private AutoDeleteOtpAction(final boolean force) {
        super();
        actionParameters.putBoolean(KEY_FORCE, force);
    }

    @Override
    protected Object executeAction() {
        requestBackgroundWork();
        return null;
    }

    @Override
    protected Bundle doBackgroundWork() {
        if (!isEnabled() || !PhoneUtils.getDefault().isDefaultSmsApp()) {
            return null;
        }
        final long now = System.currentTimeMillis();
        final boolean force = actionParameters.getBoolean(KEY_FORCE, false);
        final BuglePrefs prefs = BuglePrefs.getApplicationPrefs();
        if (!force) {
            final long lastRun = prefs.getLong(
                    BuglePrefsKeys.LAST_OTP_CLEANUP_TIME,
                    BuglePrefsKeys.LAST_OTP_CLEANUP_TIME_DEFAULT);
            if (now - lastRun < CLEANUP_INTERVAL_MS) {
                return null;
            }
        }
        prefs.putLong(BuglePrefsKeys.LAST_OTP_CLEANUP_TIME, now);

        final long cutoff = now - OTP_RETENTION_MS;
        final DatabaseWrapper db = DataModel.get().getDatabase();

        final String sql = "SELECT m." + MessageColumns._ID
                + ", m." + MessageColumns.CONVERSATION_ID
                + ", m." + MessageColumns.SMS_MESSAGE_URI
                + ", p." + PartColumns.TEXT
                + " FROM " + DatabaseHelper.MESSAGES_TABLE + " AS m"
                + " JOIN " + DatabaseHelper.PARTS_TABLE + " AS p"
                + " ON p." + PartColumns.MESSAGE_ID + " = m." + MessageColumns._ID
                + " WHERE m." + MessageColumns.PROTOCOL + " = " + MessageData.PROTOCOL_SMS
                + " AND m." + MessageColumns.STATUS + " = "
                + MessageData.BUGLE_STATUS_INCOMING_COMPLETE
                + " AND m." + MessageColumns.RECEIVED_TIMESTAMP + " <= ?"
                + " AND p." + PartColumns.TEXT + " IS NOT NULL"
                + " AND p." + PartColumns.CONTENT_URI + " IS NULL";

        final List<OtpCandidate> toDelete = new ArrayList<>();
        try (Cursor cursor = db.rawQuery(sql, new String[] { String.valueOf(cutoff) })) {
            while (cursor != null && cursor.moveToNext()) {
                final String messageId = cursor.getString(0);
                final String conversationId = cursor.getString(1);
                final String smsUri = cursor.getString(2);
                final String text = cursor.getString(3);
                if (OtpDetector.isOtpMessage(text)) {
                    toDelete.add(new OtpCandidate(messageId, conversationId, smsUri));
                }
            }
        }

        if (toDelete.isEmpty()) {
            return null;
        }

        final Set<String> affectedConversations = new HashSet<>();
        int deletedCount = 0;
        for (final OtpCandidate candidate : toDelete) {
            if (BugleDatabaseOperations.deleteMessage(db, candidate.messageId) > 0) {
                deletedCount++;
                affectedConversations.add(candidate.conversationId);
                if (!TextUtils.isEmpty(candidate.smsUri)) {
                    MmsUtils.deleteMessage(Uri.parse(candidate.smsUri));
                }
            }
        }

        if (deletedCount > 0) {
            LogUtil.i(TAG, "AutoDeleteOtpAction: Deleted " + deletedCount + " expired OTPs");
            for (final String conversationId : affectedConversations) {
                MessagingContentProvider.notifyMessagesChanged(conversationId);
            }
            MessagingContentProvider.notifyConversationListChanged();
        }
        return null;
    }

    private static final class OtpCandidate {
        final String messageId;
        final String conversationId;
        final String smsUri;

        OtpCandidate(final String messageId, final String conversationId, final String smsUri) {
            this.messageId = messageId;
            this.conversationId = conversationId;
            this.smsUri = smsUri;
        }
    }

    private AutoDeleteOtpAction(final Parcel in) {
        super(in);
    }

    public static final Parcelable.Creator<AutoDeleteOtpAction> CREATOR =
            new Parcelable.Creator<>() {
                @Override
                public AutoDeleteOtpAction createFromParcel(final Parcel in) {
                    return new AutoDeleteOtpAction(in);
                }

                @Override
                public AutoDeleteOtpAction[] newArray(final int size) {
                    return new AutoDeleteOtpAction[size];
                }
            };

    @Override
    public void writeToParcel(@NonNull final Parcel parcel, final int flags) {
        writeActionToParcel(parcel, flags);
    }
}
