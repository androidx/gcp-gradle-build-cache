/*
 * Copyright 2023 The Android Open Source Project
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

package androidx.build.gradle.s3buildcache

import androidx.build.gradle.core.StorageService
import org.gradle.api.logging.Logging
import software.amazon.awssdk.core.exception.SdkClientException
import software.amazon.awssdk.core.exception.SdkException
import software.amazon.awssdk.core.exception.SdkServiceException
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.model.HeadBucketRequest
import software.amazon.awssdk.services.s3.model.NoSuchBucketException
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.model.StorageClass.REDUCED_REDUNDANCY
import java.io.File
import java.io.InputStream

class S3StorageService(
    override val bucketName: String,
    override val isPush: Boolean,
    override val isEnabled: Boolean,
    private val client: S3Client,
    private val region: String,
    private val reducedRedundancy: Boolean
) : StorageService {

    override fun load(cacheKey: String): InputStream? {
        if (!isEnabled) {
            logger.info("Not Enabled")
            return null
        }

        val request = GetObjectRequest.builder()
            .bucket(bucketName)
            .key(cacheKey)
            .build()
        logger.info("Loading $cacheKey via $request")
        return load(client, request)
    }

    override fun store(cacheKey: String, contents: ByteArray): Boolean {
        if (!isEnabled) {
            logger.info("Not Enabled")
            return false
        }

        if (!isPush) {
            logger.info("No push support")
            return false
        }

        val request = PutObjectRequest.builder()
            .bucket(bucketName)
            .key(cacheKey)
            .apply {
                if (reducedRedundancy) {
                    storageClass(REDUCED_REDUNDANCY)
                }
            }
            .build()
        logger.info("Storing $cacheKey via $request")
        return store(client, request, contents)
    }

    override fun store(cacheKey: String, contents: File): Boolean {
        if (!isEnabled) {
            logger.info("Not Enabled")
            return false
        }

        if (!isPush) {
            logger.info("No push support")
            return false
        }

        val request = PutObjectRequest.builder()
            .bucket(bucketName)
            .key(cacheKey)
            .apply {
                if (reducedRedundancy) {
                    storageClass(REDUCED_REDUNDANCY)
                }
            }
            .build()
        logger.info("Storing $cacheKey via $request")
        return store(client, request, contents)
    }

    override fun delete(cacheKey: String): Boolean {
        if (!isEnabled) {
            logger.info("Not Enabled")
            return false
        }

        if (!isPush) {
            logger.info("No push support")
            return false
        }

        val request = DeleteObjectRequest.builder()
            .bucket(bucketName)
            .key(cacheKey)
            .build()
        logger.info("Deleting $cacheKey via $request")
        return delete(client, request)
    }

    override fun validateConfiguration() {
        try {
            client.headBucket(HeadBucketRequest.builder().bucket(bucketName).build())
        }  catch(e: NoSuchBucketException) {
            throw Exception("Bucket $bucketName in $region cannot be found: ${e.message}")
        } catch  (e: SdkServiceException ) {
            throw Exception("AWS SDK exception on validating access to $bucketName in $region: ${e::class.simpleName} - ${e.message}")
        }
        catch (e: Exception) {
            logger.warn("Couldn't validate S3 client config: ${e.message}")
        }
    }

    override fun close() {
        client.close()
    }

    companion object {

        private val logger by lazy {
            Logging.getLogger("AwsS3StorageService")
        }

        private fun load(
            client: S3Client,
            request: GetObjectRequest,
        ): InputStream? {
            return try {
                val inputStream = client.getObject(request)
                val blob = inputStream.response() ?: return null
                if (blob.contentLength() == 0L) return null // return empty entries as a cache miss
                inputStream
            } catch (e: Exception) {
                logger.debug("Unable to load $request", e)
                null
            }
        }

        private fun store(
            client: S3Client,
            request: PutObjectRequest,
            contents: ByteArray
        ): Boolean {
            return try {
                client.putObject(request, RequestBody.fromBytes(contents))
                true
            } catch (e: Exception) {
                logger.debug("Unable to store $request", e)
                false
            }
        }

        private fun store(
            client: S3Client,
            request: PutObjectRequest,
            contents: File
        ): Boolean {
            return try {
                client.putObject(request, RequestBody.fromFile(contents))
                true
            } catch (e: Exception) {
                logger.debug("Unable to store $request", e)
                false
            }
        }

        private fun delete(client: S3Client, request: DeleteObjectRequest): Boolean {
            return try {
                client.deleteObject(request).deleteMarker()
            } catch (e: Exception) {
                logger.debug("Unable to delete $request", e)
                false
            }
        }
    }
}
