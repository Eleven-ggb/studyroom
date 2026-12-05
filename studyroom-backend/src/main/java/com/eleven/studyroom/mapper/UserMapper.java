package com.eleven.studyroom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eleven.studyroom.entity.User;

/**
 * 用户表 user 的 Mapper。
 *
 * 只需 BaseMapper 提供的通用 CRUD；复杂 SQL（唯一键冲突回查等）后续再补自定义方法与 XML。
 * 无需 @Mapper 注解：由 MybatisPlusConfig 上的 @MapperScan 统一扫描。
 */
public interface UserMapper extends BaseMapper<User> {
}
