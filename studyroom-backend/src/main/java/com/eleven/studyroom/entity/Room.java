package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 自习室 room。
 *
 * <p>软删除（is_deleted）+ 开放状态（room_status）是两个独立维度：</p>
 * <ul>
 *   <li>is_deleted=1：逻辑删除，软删时需同事务级联软删其座位</li>
 *   <li>room_status=0：关闭态，详情仍可查，但座位图/预约拦截 2003</li>
 * </ul>
 *
 * <p>无 DB 外键：category_id 是逻辑外键，删除分类前由应用层校验（4003）。</p>
 */
@Data
@TableName("room")
public class Room {

    /** 自习室 id */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 名称 */
    private String name;

    /** 分类 id【逻辑外键 → room_category.id】 */
    private Long categoryId;

    /** 位置 */
    private String location;

    /** 封面 URL，选填 */
    private String coverImage;

    /** 开放开始时刻（只需 < close_time） */
    private LocalTime openTime;

    /** 开放结束时刻 */
    private LocalTime closeTime;

    /** 介绍 */
    private String description;

    /** 座位数冗余值，由未删除座位派生 */
    private Integer totalSeats;

    /** 1 开放 / 0 关闭 */
    private Integer roomStatus;

    /**
     * 逻辑删除标记：0 正常 / 1 软删除。
     * MyBatis-Plus 自动在 SELECT 加 is_deleted=0，DELETE 转为 UPDATE is_deleted=1。
     */
    @TableLogic
    private Integer isDeleted;

    /** 创建时间 */
    private LocalDateTime createTime;
}
