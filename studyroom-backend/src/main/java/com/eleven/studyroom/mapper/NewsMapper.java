package com.eleven.studyroom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eleven.studyroom.entity.News;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 资讯 news 的 Mapper。
 */
public interface NewsMapper extends BaseMapper<News> {

    /**
     * 阅读量 +1（契约 C21）。
     *
     * <p>只在 {@code view_record} 当日首次写入成功（affectedRows=1）时调用，
     * 绝不允许「先查 view_count 再 set 回去」——并发下会互相覆盖，
     * 3 个并发访问最后只加 1。</p>
     */
    @Update("UPDATE news SET view_count = view_count + 1 WHERE id = #{newsId}")
    int incrementViewCount(@Param("newsId") Long newsId);
}
