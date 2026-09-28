package com.yanxi.sync.internal.web;

import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;
import com.yanxi.sync.internal.service.SyncService;

/**
 * 同步端点（计划书 36.2 SYNC / 38.2 协议）：
 * POST /sync/push（批内事务；逐条幂等；返回 accepted/conflict+服务端当前值）
 * GET /sync/pull?cursor=（全局 seq 游标分页）
 * GET /sync/status（最新 seq/时间；待上行条数由客户端 outbox 报）
 */
@RestController
@RequestMapping("/api/v1/sync")
public class SyncController {

    private final SyncService sync;

    private final com.yanxi.sync.internal.service.OfflinePackService packs;

    public SyncController(SyncService sync, com.yanxi.sync.internal.service.OfflinePackService packs) {
        this.sync = sync;
        this.packs = packs;
    }

    /** 离线题包清单/构建/内容（48.P13：下载校验防篡改）。 */
    @GetMapping("/packs")
    public Result<List<Map<String, Object>>> packs() {
        return Result.ok(packs.list());
    }

    @PostMapping("/packs/build")
    public Result<Map<String, Object>> buildPack(
            Authentication auth,
            @RequestParam(required = false) Long schemeId,
            @RequestParam(required = false) Long kpNodeId,
            @RequestParam(required = false) String scope) {
        operator(auth);
        return Result.ok(packs.build(schemeId, kpNodeId, scope));
    }

    @GetMapping("/packs/{id}/content")
    public Result<Map<String, Object>> packContent(
            Authentication auth, @org.springframework.web.bind.annotation.PathVariable Long id) {
        operator(auth);
        return Result.ok(packs.content(id));
    }

    @PostMapping("/push")
    public Result<List<Map<String, Object>>> push(Authentication auth, @RequestBody Map<String, Object> body) {
        Long userId = operator(auth);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> raw = (List<Map<String, Object>>) body.get("changes");
        if (raw == null || raw.size() > 200) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "changes 缺失或超过 200 条上限");
        }
        List<SyncService.Change> changes = raw.stream()
                .map(m -> new SyncService.Change(
                        str(m.get("entity")),
                        str(m.get("entityId")),
                        str(m.get("op")),
                        m.get("payload") instanceof Map<?, ?> pm ? (Map<String, Object>) pm : Map.of(),
                        str(m.get("clientOpId")),
                        str(m.get("clientUpdatedAt")),
                        str(m.get("deviceId"))))
                .toList();
        return Result.ok(sync.push(userId, changes));
    }

    @GetMapping("/pull")
    public Result<Map<String, Object>> pull(
            Authentication auth,
            @RequestParam(defaultValue = "0") long cursor,
            @RequestParam(defaultValue = "50") int limit) {
        return Result.ok(sync.pull(operator(auth), cursor, limit));
    }

    @GetMapping("/status")
    public Result<Map<String, Object>> status(Authentication auth) {
        return Result.ok(sync.status(operator(auth)));
    }

    private static Long operator(Authentication auth) {
        Object principal = auth.getPrincipal();
        if (principal instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.valueOf(String.valueOf(principal));
        } catch (NumberFormatException e) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "无法识别操作者");
        }
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v);
    }
}
