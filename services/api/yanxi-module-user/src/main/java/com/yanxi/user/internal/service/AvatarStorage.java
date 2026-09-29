package com.yanxi.user.internal.service;

import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.minio.BucketExistsArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.Http;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;

/**
 * 头像对象存储（user 模块内聚的 MinIO 封装——与 ingest.ObjectStorage 同配置、独立实例，
 * 避免跨模块依赖 internal 包）。
 * 键一律服务端生成：avatar/u/{userId}/{sha256}.{ext}——客户端不可指定（SSRF/遍历面=0）。
 * 惰性连接：无对象存储的模块级测试可启动上下文。
 */
@Service
public class AvatarStorage {

    private final String endpoint;

    private final String accessKey;

    private final String secretKey;

    private final String bucket;

    private volatile MinioClient client;

    private volatile boolean bucketReady;

    public AvatarStorage(
            @Value("${yanxi.minio.endpoint:http://localhost:19000}") String endpoint,
            @Value("${yanxi.minio.access-key:}") String accessKey,
            @Value("${yanxi.minio.secret-key:}") String secretKey,
            @Value("${yanxi.minio.bucket:yanxi}") String bucket) {
        this.endpoint = endpoint;
        this.accessKey = accessKey;
        this.secretKey = secretKey;
        this.bucket = bucket;
    }

    public void put(String key, InputStream in, long size, String contentType) throws Exception {
        client().putObject(
                        PutObjectArgs.builder().bucket(bucket).object(sanitize(key)).stream(in, size, Long.valueOf(-1))
                                .contentType(contentType)
                                .build());
    }

    public String presignGet(String key, int expireSeconds) throws Exception {
        return client().getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                .method(Http.Method.GET)
                .bucket(bucket)
                .object(sanitize(key))
                .expiry(expireSeconds, TimeUnit.SECONDS)
                .extraQueryParams(Map.of())
                .build());
    }

    /** 服务端读取对象流（API 流式输出给客户端——签名 URL 的 host 是容器内网段，
     *  对浏览器/手机不可达；统一走 API 端点，客户端零配置）。 */
    public java.io.InputStream get(String key) throws Exception {
        return client().getObject(io.minio.GetObjectArgs.builder()
                .bucket(bucket)
                .object(sanitize(key))
                .build());
    }

    private MinioClient client() throws Exception {
        if (client == null) {
            synchronized (this) {
                if (client == null) {
                    client = MinioClient.builder()
                            .endpoint(endpoint)
                            .credentials(accessKey, secretKey)
                            .build();
                }
            }
        }
        if (!bucketReady) {
            synchronized (this) {
                if (!bucketReady) {
                    if (!client.bucketExists(
                            BucketExistsArgs.builder().bucket(bucket).build())) {
                        client.makeBucket(
                                MakeBucketArgs.builder().bucket(bucket).build());
                    }
                    bucketReady = true;
                }
            }
        }
        return client;
    }

    private static String sanitize(String key) {
        String cleaned = key.replaceAll("[^A-Za-z0-9/._-]", "_");
        if (cleaned.contains("..")) {
            throw new IllegalArgumentException("illegal storage key");
        }
        return cleaned;
    }
}
