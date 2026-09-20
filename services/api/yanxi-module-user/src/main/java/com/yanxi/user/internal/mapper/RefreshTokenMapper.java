package com.yanxi.user.internal.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yanxi.user.internal.entity.SysRefreshToken;

/** 刷新令牌 Mapper。 */
@Mapper
public interface RefreshTokenMapper extends BaseMapper<SysRefreshToken> {

    @Select("SELECT * FROM sys_refresh_token WHERE token_hash = #{tokenHash} LIMIT 1")
    SysRefreshToken findByHash(@Param("tokenHash") String tokenHash);

    /** 复用检测：吊销该用户全部令牌（全端下线，计划书 39.1）。 */
    @Update("UPDATE sys_refresh_token SET revoked_at = NOW(3), updated_at = NOW(3) "
            + "WHERE user_id = #{userId} AND revoked_at IS NULL")
    int revokeAllForUser(@Param("userId") Long userId);
}
