/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.common

import android.database.Cursor
import android.provider.BaseColumns
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

class CursorList<T : Any>(private val cursor: Cursor?, private val bind: (Cursor) -> T) {
    val size = cursor?.count ?: 0
    private val rows = arrayOfNulls<Any>(size)
    private val ids = arrayOfNulls<String>(size)
    private val idColumn by lazy { cursor?.getColumnIndexOrThrow(BaseColumns._ID) ?: -1 }

    fun idAt(index: Int): String {
        ids[index]?.let { return it }
        if (cursor == null || cursor.isClosed || !cursor.moveToPosition(index)) {
            return "closed:$index"
        }
        return cursor.getString(idColumn).also { ids[index] = it }
    }

    @Suppress("UNCHECKED_CAST")
    operator fun get(index: Int): T? {
        rows[index]?.let { return it as T }
        if (cursor == null || cursor.isClosed || !cursor.moveToPosition(index)) return null
        return bind(cursor).also { rows[index] = it }
    }
}

class LoaderScope(owner: LifecycleOwner) : LifecycleOwner, ViewModelStoreOwner {
    override val lifecycle: Lifecycle = owner.lifecycle
    override val viewModelStore = ViewModelStore()

    fun clear() = viewModelStore.clear()
}
