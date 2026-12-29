/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package androidx.build.gradle.gcpbuildcache

import androidx.build.gradle.core.StorageService
import org.gradle.caching.BuildCacheEntryReader
import org.gradle.caching.BuildCacheEntryWriter
import org.gradle.caching.BuildCacheKey
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * An [OutOfMemoryError] thrown while a cache operation runs must not escape the service:
 * Gradle's remote cache handle catches [Exception] only, so the error is rethrown wrapped
 * in one and the build keeps going.
 */
class GcpBuildCacheServiceTest {

    private class ErroringStorageService : StorageService {
        override val bucketName = "cache"
        override val isPush = true
        override val isEnabled = true

        override fun load(cacheKey: String): InputStream {
            return object : InputStream() {
                override fun read(): Int = throw OutOfMemoryError("simulated load error")
            }
        }

        override fun store(cacheKey: String, contents: ByteArray): Boolean =
            throw OutOfMemoryError("simulated store error")

        override fun store(cacheKey: String, contents: File): Boolean =
            throw OutOfMemoryError("simulated store error")

        override fun delete(cacheKey: String) = true

        override fun validateConfiguration() {}

        override fun close() {}
    }

    private fun buildCacheService() = GcpBuildCacheService(
        projectId = "project",
        bucketName = "bucket",
        gcpCredentials = ExportedKeyGcpCredentials(File("unused")),
        messageOnAuthenticationFailure = "Please re-authenticate",
        isPush = true,
        isEnabled = true,
        storageService = ErroringStorageService()
    )

    @Test
    fun testLoadErrorIsWrappedInAnException() {
        val service = buildCacheService()
        val reader = BuildCacheEntryReader { it.read() }
        val exception = assertThrows(RuntimeException::class.java) {
            service.load(CACHE_KEY, reader)
        }
        assert(exception.cause is OutOfMemoryError)
    }

    @Test
    fun testStoreErrorIsWrappedInAnException() {
        val service = buildCacheService()
        val writer = object : BuildCacheEntryWriter {
            override fun writeTo(output: OutputStream) {
                output.write(1)
            }

            override fun getInputStream(): InputStream {
                throw UnsupportedOperationException()
            }

            override fun getSize(): Long = 1
        }
        val exception = assertThrows(RuntimeException::class.java) {
            service.store(CACHE_KEY, writer)
        }
        assert(exception.cause is OutOfMemoryError)
    }

    private object CACHE_KEY : BuildCacheKey {
        override fun getHashCode() = "test-key"
        override fun toByteArray() = "test-key".toByteArray()
        override fun toString() = "test-key"
    }
}