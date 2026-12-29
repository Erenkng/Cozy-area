package com.eren.muzik.core

import android.os.Process
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Uzun ses hesapları (dinleme, geçiş, ölçüm) için iki iplik. Önceliği sıradanın altındadır: ekran çizilirken yol verir, telefon
 * boşken tam hızda çalışır. Sistemin "arka plan" düzeyine inmez; o düzey işi yavaş çekirdeklere hapseder, geçiş yetişmezdi.
 */
val CalmWork: CoroutineDispatcher by lazy {
    ThreadPoolExecutor(2, 2, 20, TimeUnit.SECONDS, LinkedBlockingQueue()) { work ->
        Thread({ Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT + 4); work.run() }, "sakin")
    }.apply { allowCoreThreadTimeOut(true) }.asCoroutineDispatcher()
}
