package com.github.zly2006.zhihu.viewmodel.filter

import androidx.room3.Room
import com.github.zly2006.zhihu.data.ohosAppDataDirectoryPath

private val ohosContentFilterDatabase by lazy {
    buildContentFilterDatabase(
        Room.databaseBuilder<ContentFilterDatabase>(
            name = "${ohosAppDataDirectoryPath()}/content-filter.db",
        ),
    )
}

internal actual fun nativeContentFilterDatabase(): ContentFilterDatabase = ohosContentFilterDatabase
