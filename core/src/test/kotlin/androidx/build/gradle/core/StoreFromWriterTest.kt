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

package androidx.build.gradle.core

import org.gradle.caching.BuildCacheEntryWriter
import org.junit.Test
import java.io.File
import java.io.InputStream
import java.io.OutputStream

class StoreFromWriterTest {

    private class TestBuildCacheEntryWriter(
        private val data: ByteArray
    ) : BuildCacheEntryWriter {
        override fun writeTo(output: OutputStream) {
            output.write(data)
        }

        override fun getInputStream(): InputStream {
            return data.inputStream()
        }

        override fun getSize(): Long {
            return data.size.toLong()
        }
    }

    private class RecordingStorageService : StorageService {
        override val bucketName = "cache"
        override val isPush = true
        override val isEnabled = true
        val storedBytes = mutableListOf<ByteArray>()
        val storedFiles = mutableListOf<File>()

        override fun load(cacheKey: String) = null

        override fun store(cacheKey: String, contents: ByteArray): Boolean {
            storedBytes.add(contents)
            return true
        }

        override fun store(cacheKey: String, contents: File): Boolean {
            storedBytes.add(contents.readBytes())
            storedFiles.add(contents)
            return true
        }

        override fun delete(cacheKey: String) = true

        override fun validateConfiguration() {}

        override fun close() {}
    }

    @Test
    fun testSmallEntryIsStoredFromFile() {
        val storageService = RecordingStorageService()
        val data = "The quick brown fox jumped over the lazy dog".toByteArray(Charsets.UTF_8)
        storageService.store(CACHE_KEY, TestBuildCacheEntryWriter(data))
        assert(storageService.storedBytes.single().contentEquals(data))
        // the temporary file is deleted once the store call returns
        assert(!storageService.storedFiles.single().exists())
    }

    @Test
    fun testLargeEntryIsStoredFromFile() {
        val storageService = RecordingStorageService()
        // Fill with a repeating byte, since a huge constant is impractical
        val data = ByteArray(50 * 1024 * 1024 + 1) {
            (it % 251).toByte()
        }
        storageService.store(CACHE_KEY, TestBuildCacheEntryWriter(data))
        assert(storageService.storedBytes.single().contentEquals(data))
        // the temporary file is deleted once the store call returns
        assert(!storageService.storedFiles.single().exists())
    }

    companion object {
        private const val CACHE_KEY = "test-store.txt"
    }
}
