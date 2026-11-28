package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 帖子分类 post_category。
 *
 * <p>name 全表唯一（uk_name），重名 4007；删除前校验其下无帖子（否则 4006）。</p>
 */
@Data
@TableName("post_category")
public class PostCategory {

    /** 分类 id */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 分类名，全表唯一 */
    private String name;

    /** 创建时间（支撑默认 createTime 排序） */
    private LocalDateTime createTime;
}
