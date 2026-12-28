/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.conversation

/**
 * Dedicated bubble-capable host for {@link ConversationActivity} so Android Bubbles can embed
 * and launch independent conversation windows without altering standard task navigation.
 */
class BubbleConversationActivity : ConversationActivity()
