package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 自习室分类 room_category。
 *
 * <p>name 全表唯一（uk_name），重名抛 4007；删除前需校验其下无自习室（否则 4003）。</p>
 */
@Data
@TableName("room_category")
public class RoomCategory {

    /** 分类 id */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 分类名，全表唯一 */
    private String name;

    /** 创建时间 */
    private LocalDateTime createTime;
}
