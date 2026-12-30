package com.hsisa.tarjemlia

import android.content.Context
import io.github.yinvoker.foxlet.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.function.Consumer

object FoxletHelper {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val mutex = Mutex()
    private var foxlet: Foxlet? = null
    private var model: InstalledModel? = null
    private val pair = LanguagePair("en", "ar")

    private suspend fun client(ctx: Context): Foxlet {
        foxlet?.let { return it }
        val f = Foxlet.create(ctx.applicationContext) {
            translation { threading = Threading.Fixed(2) }
        }
        foxlet = f
        return f
    }

    private suspend fun readyModel(ctx: Context): InstalledModel {
        model?.let { return it }
        val m = client(ctx).models.prepare(pair, PreparePolicy.LocalOnly)
        model = m
        return m
    }

    @JvmStatic
    fun download(ctx: Context, progress: Consumer<Int>, done: Consumer<Boolean>) {
        scope.launch {
            try {
                mutex.withLock {
                    model = client(ctx).models.prepare(pair, PreparePolicy.LocalOrBundled) { p ->
                        if (p.totalBytes > 0) {
                            val pct = (p.downloadedBytes * 100 / p.totalBytes).toInt()
                            scope.launch { progress.accept(pct) }
                        }
                    }
                }
                done.accept(true)
            } catch (e: Exception) {
                done.accept(false)
            }
        }
    }

    @JvmStatic
    fun isDownloaded(ctx: Context, done: Consumer<Boolean>) {
        scope.launch {
            try {
                mutex.withLock { readyModel(ctx) }
                done.accept(true)
            } catch (e: Exception) {
                done.accept(false)
            }
        }
    }

    @JvmStatic
    fun translate(ctx: Context, text: String, ok: Consumer<String>, fail: Runnable) {
        scope.launch {
            try {
                val ar = mutex.withLock {
                    client(ctx).translator.translate(text, readyModel(ctx))
                }
                ok.accept(ar)
            } catch (e: Exception) {
                fail.run()
            }
        }
    }

    @JvmStatic
    fun translateBatch(ctx: Context, texts: List<String>, ok: Consumer<List<String>>, fail: Runnable) {
        scope.launch {
            try {
                val ar = mutex.withLock {
                    client(ctx).translator.translate(texts, readyModel(ctx))
                }
                ok.accept(ar)
            } catch (e: Exception) {
                fail.run()
            }
        }
    }
}
