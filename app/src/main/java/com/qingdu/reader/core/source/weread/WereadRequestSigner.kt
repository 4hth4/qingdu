package com.qingdu.reader.core.source.weread

internal object WereadRequestSigner {
    fun createHeaders(
        url: String,
        method: String,
        body: ByteArray?,
        secret: String
    ): Map<String, String> {
        throw UnsupportedOperationException("微信读书 v3 签名实现未包含在本开源版本中，如需启用该书源请自行实现签名算法")
    }
}
