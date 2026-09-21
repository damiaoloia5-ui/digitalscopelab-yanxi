package com.yanxi.ingest.internal.service;

import java.util.Map;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.ObjectMapper;

/** 任务投递（API → Redis Stream `ai:tasks` → ai-worker 消费；计划书 29.2）。 */
@Service
public class TaskDispatcher {

    public static final String STREAM = "ai:tasks";

    private final StringRedisTemplate redis;

    private final ObjectMapper objectMapper;

    public TaskDispatcher(StringRedisTemplate redis, ObjectMapper objectMapper) {
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    public RecordId dispatch(String taskType, Map<String, Object> payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            return redis.opsForStream()
                    .add(StreamRecords.newRecord().in(STREAM).ofMap(Map.of("type", taskType, "payload", json)));
        } catch (Exception e) {
            throw new IllegalStateException("dispatch failed", e);
        }
    }
}
