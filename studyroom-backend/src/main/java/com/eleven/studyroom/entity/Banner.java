package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 轮播图 banner。
 *
 * <p>物理删除。列表按 sort 升序（order 默认 asc），非分页接口。</p>
 */
@Data
@TableName("banner")
public class Banner {

    /** 轮播图 id */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 图片 URL */
    private String imageUrl;

    /** 跳转链接，可空 */
    private String linkUrl;

    /** 轮播顺序，默认升序 */
    private Integer sort;

    /** 创建时间（默认 createTime 排序兜底） */
    private LocalDateTime createTime;
}
