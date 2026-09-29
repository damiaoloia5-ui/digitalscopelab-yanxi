package com.yanxi.ingest.internal.service;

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
 * 对象存储封装（MinIO，S3 兼容）。
 * 存储键一律服务端生成（sha256 派生），杜绝客户端路径/键注入（39.3）。
 * 惰性连接：Bean 创建不依赖 MinIO 可用（无对象存储的模块级测试可启动上下文）。
 */
@Service
public class ObjectStorage {

    private final String endpoint;

    private final String accessKey;

    private final String secretKey;

    private final String bucket;

    private volatile MinioClient client;

    private volatile boolean bucketReady;

    public ObjectStorage(
            @Value("${yanxi.minio.endpoint:http://localhost:19000}") String endpoint,
            @Value("${yanxi.minio.access-key:}") String accessKey,
            @Value("${yanxi.minio.secret-key:}") String secretKey,
            @Value("${yanxi.minio.bucket:yanxi}") String bucket) {
        this.endpoint = endpoint;
        this.accessKey = accessKey;
        this.secretKey = secretKey;
        this.bucket = bucket;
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

    /** 上传字节流；key 由服务端拼接（只允许 [a-z0-9/.-]，调用方传相对段）。 */
    public void put(String key, InputStream in, long size, String contentType) throws Exception {
        client().putObject(
                        PutObjectArgs.builder().bucket(bucket).object(sanitize(key)).stream(in, size, Long.valueOf(-1))
                                .contentType(contentType)
                                .build());
    }

    /** 预签名下载 URL（审核台原图/页面渲染查看）。 */
    public String presignGet(String key, int expireSeconds) throws Exception {
        return client().getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                .method(Http.Method.GET)
                .bucket(bucket)
                .object(sanitize(key))
                .expiry(expireSeconds, TimeUnit.SECONDS)
                .extraQueryParams(Map.of())
                .build());
    }

    /** 服务端读取对象流（内容图流式输出：签名 URL 的 host 是容器内网段，浏览器不可达）。 */
    public java.io.InputStream stream(String key) throws Exception {
        return client().getObject(io.minio.GetObjectArgs.builder()
                .bucket(bucket)
                .object(sanitize(key))
                .build());
    }

    private static String sanitize(String key) {
        String cleaned = key.replaceAll("[^A-Za-z0-9/._-]", "_");
        if (cleaned.contains("..")) {
            throw new IllegalArgumentException("illegal storage key");
        }
        return cleaned;
    }
}
