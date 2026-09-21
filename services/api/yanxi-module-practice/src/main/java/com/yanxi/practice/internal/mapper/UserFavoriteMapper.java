package com.yanxi.practice.internal.mapper;

import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yanxi.practice.internal.entity.UserFavorite;

/** 收藏（UserFavorite）Mapper。 */
@Mapper
public interface UserFavoriteMapper extends BaseMapper<UserFavorite> {}
