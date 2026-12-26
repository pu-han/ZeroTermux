package com.termux.zerocore.utils

import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

object AppExecutors {

    val io: ExecutorService = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "zt-io").apply { isDaemon = true }
    }

    fun io(task: Runnable) {
        io.execute(task)
    }
}
