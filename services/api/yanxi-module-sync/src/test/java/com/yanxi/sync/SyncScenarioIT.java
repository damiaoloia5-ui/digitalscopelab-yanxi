package com.yanxi.sync;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import com.yanxi.sync.internal.service.SyncService;
import com.yanxi.sync.internal.service.SyncService.Change;

/**
 * 同步合并逻辑 IT（44.8：38.3 冲突场景表逐条断言）：
 * ① 两设备同题作答 → 两条 attempt 都入库（append-only，不覆盖不丢失）；
 * ② 会话题状态 LWW（新时间戳胜；同时间戳 device 字典序决胜；旧时间戳落败=conflict 记录不覆盖）；
 * ③ 收藏 LWW（离线取消 vs 收藏——最后操作生效）；
 * ④ client_session_key 幂等（离线会话重放不重复建）；
 * ⑤ client_op_id 幂等（同 op 重推 → duplicate=true 无新行）；
 * ⑥ pull 游标分页 + status。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = "spring.flyway.locations=classpath:db/migration-sync,classpath:db/migration-synctest")
class SyncScenarioIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private SyncService sync;

    @Autowired
    private JdbcTemplate jdbc;

    private static final Long USER = 9901L;

    private static int opSeq = 0;

    private Change change(
            String entity, String entityId, Map<String, Object> payload, String updatedAt, String deviceId) {
        return new Change(entity, entityId, "UPSERT", payload, "op-" + (++opSeq), updatedAt, deviceId);
    }

    @Test
    void scenarioAllRows() {
        // ① 两设备同题作答（append-only）——题先登记为 PUBLISHED（RP-2 红线校验）
        Long qid = 123456L;
        jdbc.update(
                "INSERT INTO qb_question (id, publish_status, origin) VALUES (?, 'PUBLISHED', 'REAL_EXAM') "
                        + "AS new ON DUPLICATE KEY UPDATE publish_status = new.publish_status",
                qid);
        var r1 = sync.push(
                USER,
                List.of(change(
                        "ATTEMPT",
                        "q-" + qid + "-d1",
                        Map.of("questionId", qid, "answer", "A", "result", "CORRECT", "timeSpentMs", 5000),
                        "2026-09-28T10:00:00",
                        "device-A")));
        var r2 = sync.push(
                USER,
                List.of(change(
                        "ATTEMPT",
                        "q-" + qid + "-d2",
                        Map.of("questionId", qid, "answer", "B", "result", "WRONG", "timeSpentMs", 8000),
                        "2026-09-28T11:00:00",
                        "device-B")));
        assertThat(r1.get(0).get("accepted")).isEqualTo(true);
        assertThat(r2.get(0).get("accepted")).isEqualTo(true);
        Integer attempts = jdbc.queryForObject(
                "SELECT COUNT(*) FROM gr_attempt WHERE user_id = ? AND question_id = ?", Integer.class, USER, qid);
        assertThat(attempts).as("两设备作答都保留").isEqualTo(2);

        // ② SESSION_STATE LWW：新时间戳胜
        var newer = sync.push(
                USER,
                List.of(change(
                        "SESSION_STATE",
                        "sess-1",
                        Map.of("currentAnswer", "B", "clientUpdatedAt", "2026-09-28T12:00:00"),
                        "2026-09-28T12:00:00",
                        "device-B")));
        assertThat(newer.get(0).get("accepted")).isEqualTo(true);
        // 旧时间戳到达 → conflict（LWW 落败，记录不覆盖）
        var older = sync.push(
                USER,
                List.of(change(
                        "SESSION_STATE",
                        "sess-1",
                        Map.of("currentAnswer", "A", "clientUpdatedAt", "2026-09-28T09:00:00"),
                        "2026-09-28T09:00:00",
                        "device-A")));
        assertThat(older.get(0).get("accepted")).isEqualTo(false);
        assertThat((String) older.get(0).get("conflictReason")).contains("LWW");
        // 服务端当前值 = 较新者
        Map<?, ?> sv = (Map<?, ?>) older.get(0).get("serverValue");
        assertThat(String.valueOf(((Map<?, ?>) sv.get("payload")).get("currentAnswer")))
                .isEqualTo("B");
        // 同时间戳 → device 字典序决胜：device-B 已在 12:00，device-A 同时间推 → 落败
        var tieA = sync.push(
                USER,
                List.of(change(
                        "SESSION_STATE",
                        "sess-1",
                        Map.of("currentAnswer", "A", "clientUpdatedAt", "2026-09-28T12:00:00"),
                        "2026-09-28T12:00:00",
                        "device-A")));
        assertThat(tieA.get(0).get("accepted")).isEqualTo(false);

        // ③ 收藏 LWW：先收藏（d1 12:00）再取消（d2 13:00）→ 最终未收藏
        sync.push(
                USER,
                List.of(change(
                        "FAVORITE",
                        "fav-" + qid,
                        Map.of("questionId", qid, "enabled", true),
                        "2026-09-28T12:00:00",
                        "device-A")));
        Integer favCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user_favorite WHERE user_id = ? AND question_id = ? AND deleted_at IS NULL",
                Integer.class,
                USER,
                qid);
        assertThat(favCount).isEqualTo(1);
        sync.push(
                USER,
                List.of(change(
                        "FAVORITE",
                        "fav-" + qid,
                        Map.of("questionId", qid, "enabled", false),
                        "2026-09-28T13:00:00",
                        "device-B")));
        Integer favAfter = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user_favorite WHERE user_id = ? AND question_id = ? AND deleted_at IS NULL",
                Integer.class,
                USER,
                qid);
        assertThat(favAfter).as("LWW 取消生效").isEqualTo(0);

        // ④ client_session_key 幂等
        Map<String, Object> sessPayload = Map.of("clientSessionKey", "csk-abc", "mode", "RANDOM");
        var s1 = sync.push(
                USER, List.of(change("SESSION_CREATE", "csk-abc", sessPayload, "2026-09-28T10:30:00", "device-A")));
        assertThat(s1.get(0).get("accepted")).isEqualTo(true);
        var s2 = sync.push(
                USER, List.of(change("SESSION_CREATE", "csk-abc", sessPayload, "2026-09-28T10:30:00", "device-A")));
        assertThat(s2.get(0).get("accepted")).isEqualTo(false);
        Integer sessionCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pr_session WHERE user_id = ? AND client_session_key = 'csk-abc'",
                Integer.class,
                USER);
        assertThat(sessionCount).as("重放不重建").isEqualTo(1);

        // ⑤ client_op_id 重放 → duplicate
        Change replay = new Change(
                "ATTEMPT",
                "q-" + qid + "-d1",
                "UPSERT",
                Map.of("questionId", qid, "answer", "A", "result", "CORRECT"),
                "op-1",
                "2026-09-28T10:00:00",
                "device-A");
        var r3 = sync.push(USER, List.of(replay));
        assertThat(r3.get(0).get("duplicate")).isEqualTo(true);
        Integer attemptsAfterReplay = jdbc.queryForObject(
                "SELECT COUNT(*) FROM gr_attempt WHERE user_id = ? AND question_id = ?", Integer.class, USER, qid);
        assertThat(attemptsAfterReplay).as("重放不新增 attempt").isEqualTo(2);

        // ⑥ pull 游标 + status
        var page1 = sync.pull(USER, 0, 3);
        assertThat((List<?>) page1.get("changes")).hasSize(3);
        Long nextCursor = ((Number) page1.get("nextCursor")).longValue();
        var page2 = sync.pull(USER, nextCursor, 50);
        assertThat(((List<?>) page2.get("changes")).size()).isGreaterThan(0);
        var status = sync.status(USER);
        assertThat(((Number) status.get("latestSeq")).longValue()).isGreaterThanOrEqualTo(nextCursor);

        // RP-2 回归：未发布题 attempt 被红线拒绝
        Long draftQ = 999001L;
        jdbc.update("INSERT INTO qb_question (id, publish_status, origin) VALUES (?, 'DRAFT', 'REAL_EXAM')", draftQ);
        var draftTry = sync.push(
                USER,
                List.of(change(
                        "ATTEMPT",
                        "q-draft",
                        Map.of("questionId", draftQ, "answer", "A", "result", "CORRECT"),
                        "2026-09-28T10:00:00",
                        "device-A")));
        assertThat(draftTry.get(0).get("accepted")).isEqualTo(false);
        // RP-2 回归：非法 deviceId 被拒
        var spoof = sync.push(
                USER,
                List.of(new SyncService.Change(
                        "ATTEMPT",
                        "q-spoof",
                        "APPEND",
                        Map.of("questionId", qid, "answer", "A", "result", "CORRECT"),
                        "bad op!",
                        "2026-09-28T10:00:00",
                        "../../evil")));
        assertThat(spoof.get(0).get("accepted")).isEqualTo(false);
        assertThat((String) spoof.get(0).get("conflictReason")).contains("非法");

        // LWW 比较器边界（纯函数语义）
        assertThat(SyncService.compareLww("2026-09-28T12:00:00", "device-A", "2026-09-28T12:00:00", "device-B"))
                .isNegative();
        assertThat(SyncService.compareLww("2026-09-28T12:00:01", "device-A", "2026-09-28T12:00:00", "device-Z"))
                .isPositive();
    }
}
