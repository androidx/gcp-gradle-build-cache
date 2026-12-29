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

import org.gradle.api.logging.Logger

/**
 * Runs a single cache operation, containing an [Error] thrown while it runs (e.g. an
 * [OutOfMemoryError] on a daemon whose heap is nearly exhausted): Gradle's remote cache
 * handle catches [Exception] only, so an [Error] would escape it and kill the build.
 * The error is logged and rethrown wrapped in an [Exception], which makes Gradle treat
 * it like any other cache failure and stop using the remote cache for the rest of the
 * build.
 */
inline fun <T> containCacheError(logger: Logger, cacheKey: String, operation: () -> T): T {
    return try {
        operation()
    } catch (error: Error) {
        logger.warn("Cache operation failed for $cacheKey", error)
        throw RuntimeException("Cache operation failed for $cacheKey", error)
    }
}