plugins {
    alias(libs.plugins.px4gcs.jvm.library)
    alias(libs.plugins.px4gcs.hilt)
}

dependencies {
    // 공개 타입(CoroutineScope, CoroutineDispatcher)이 coroutines 타입이라 쓰는 쪽에도 보여야 한다
    api(libs.kotlinx.coroutines.core)
}
