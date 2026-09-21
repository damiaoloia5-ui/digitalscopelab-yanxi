package com.yanxi.practice.internal.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.practice.internal.entity.UserFavorite;
import com.yanxi.practice.internal.mapper.UserFavoriteMapper;

/** 收藏（软删；数据隔离同 practice 红线）。 */
@Service
public class FavoriteService {

    private final UserFavoriteMapper favoriteMapper;

    public FavoriteService(UserFavoriteMapper favoriteMapper) {
        this.favoriteMapper = favoriteMapper;
    }

    @Transactional
    public Map<String, Object> toggle(Long userId, Long questionId, String groupName) {
        UserFavorite existing = favoriteMapper.selectOne(Wrappers.<UserFavorite>lambdaQuery()
                .eq(UserFavorite::getUserId, userId)
                .eq(UserFavorite::getQuestionId, questionId)
                .isNull(UserFavorite::getDeletedAt));
        if (existing != null) {
            existing.setDeletedAt(LocalDateTime.now());
            favoriteMapper.updateById(existing);
            return Map.of("favorited", false);
        }
        UserFavorite f = new UserFavorite();
        f.setUserId(userId);
        f.setQuestionId(questionId);
        f.setGroupName(groupName);
        favoriteMapper.insert(f);
        return Map.of("favorited", true);
    }

    public List<Map<String, Object>> list(Long userId) {
        List<UserFavorite> list = favoriteMapper.selectList(Wrappers.<UserFavorite>lambdaQuery()
                .eq(UserFavorite::getUserId, userId)
                .isNull(UserFavorite::getDeletedAt)
                .orderByDesc(UserFavorite::getId));
        List<Map<String, Object>> out = new ArrayList<>();
        for (UserFavorite f : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("questionId", f.getQuestionId());
            m.put("groupName", f.getGroupName());
            m.put("createdAt", String.valueOf(f.getCreatedAt()));
            out.add(m);
        }
        return out;
    }

    private void owned(Long userId, Long questionId) {
        UserFavorite f = favoriteMapper.selectOne(Wrappers.<UserFavorite>lambdaQuery()
                .eq(UserFavorite::getUserId, userId)
                .eq(UserFavorite::getQuestionId, questionId));
        if (f == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "收藏不存在");
        }
    }
}
