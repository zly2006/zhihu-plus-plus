package com.github.zly2006.zhihu.data

private var ohosDataDirProvider: () -> String = { "/data/storage/el2/base/files" }

fun configureOhosAppDataDirectoryProvider(provider: () -> String) {
    ohosDataDirProvider = provider
}

fun ohosAppDataDirectoryPath(): String = ohosDataDirProvider()
