package com.github.zly2006.zhihu.viewmodel.local

import androidx.room3.Room
import com.github.zly2006.zhihu.data.ohosAppDataDirectoryPath

private val ohosLocalContentDatabase by lazy {
    buildLocalContentDatabase(
        Room.databaseBuilder<LocalContentDatabase>(
            name = "${ohosAppDataDirectoryPath()}/local-content.db",
        ),
    )
}

internal actual fun nativeLocalContentDatabase(): LocalContentDatabase? = ohosLocalContentDatabase
