package com.yanxi.user.internal.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import com.yanxi.user.internal.mapper.RefreshTokenMapper;

/**
 * 令牌吊销（独立事务）：复用检测路径「先吊销、后抛异常」——若与业务同事务，
 * 异常回滚会连带撤销吊销（计划书 39.1 全端下线必须落库）。
 */
@Service
public class TokenRevocationService {

    private final RefreshTokenMapper refreshTokenMapper;

    public TokenRevocationService(RefreshTokenMapper refreshTokenMapper) {
        this.refreshTokenMapper = refreshTokenMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeAllForUser(Long userId) {
        refreshTokenMapper.revokeAllForUser(userId);
    }
}
