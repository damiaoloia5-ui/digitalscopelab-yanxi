package com.yanxi.user.internal.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yanxi.user.internal.entity.SysUser;

/** 用户 Mapper：全部参数绑定，禁止拼接 SQL（计划书 39.4 红线）。 */
@Mapper
public interface UserMapper extends BaseMapper<SysUser> {

    @Select("SELECT * FROM sys_user WHERE email = #{email} LIMIT 1")
    SysUser findByEmail(@Param("email") String email);

    @Select("SELECT * FROM sys_user WHERE uuid = #{uuid} LIMIT 1")
    SysUser findByUuid(@Param("uuid") String uuid);
}
