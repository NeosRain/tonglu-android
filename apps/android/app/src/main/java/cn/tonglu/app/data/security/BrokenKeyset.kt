package cn.tonglu.app.data.security

/**
 * 加密容器的 keyset 再也解不开（主密钥与 keyset 对不上，KeyStore MAC 校验失败等）。
 * 这种容器里的内容已经无法恢复，只能删掉重建；其他故障（设备锁着、存储满）不能删。
 */
fun isBrokenKeyset(error: Throwable): Boolean =
    generateSequence(error) { it.cause }.take(8).any {
        it is javax.crypto.AEADBadTagException || it is javax.crypto.BadPaddingException ||
            it.javaClass.simpleName == "InvalidProtocolBufferException" ||
            (it.javaClass.name == "android.security.KeyStoreException" &&
                it.message?.contains("MAC verification failed", ignoreCase = true) == true) ||
            (it is java.security.GeneralSecurityException &&
                it.message?.contains("decryption failed", ignoreCase = true) == true)
    }
