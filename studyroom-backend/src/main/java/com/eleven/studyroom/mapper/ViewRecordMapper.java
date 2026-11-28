package com.eleven.studyroom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eleven.studyroom.entity.ViewRecord;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;

/**
 * 浏览记录 view_record 的 Mapper。
 *
 * <p><b>浏览防刷的全部秘密就在这一个 INSERT 里：</b>
 * {@code uk_view(visitor_id, target_type, target_id, view_date)} 保证
 * 「同一访客 + 同一内容 + 同一自然日」只有一行。{@code INSERT IGNORE} 把重复访问
 * 变成 0 行受影响，业务层据此决定要不要给 view_count +1。</p>
 *
 * <p><b>为什么不先 SELECT 判存在：</b>并发下两个请求会同时查到「没记录」然后都去 insert，
 * 一个撞唯一键抛异常。让唯一索引裁决，既没有竞态也不需要额外加锁。</p>
 *
 * <p><b>为什么 view_date 由 Java 传入而不是 SQL 里 CURDATE()：</b>「当日」必须按东八区算，
 * 数据库会话时区虽已配 Asia/Shanghai，但应用与库的时区一旦不一致（比如换库、走 UTC 容器），
 * 「今天」就会错位到前一天，导致跨零点重复计数。统一在应用侧用显式时区生成日期，
 * 口径只有一处。</p>
 */
public interface ViewRecordMapper extends BaseMapper<ViewRecord> {

    /**
     * 幂等写入当日浏览记录。
     *
     * @param visitorId  访客标识（登录 uid / 匿名 IP+UA 摘要）
     * @param targetType post / news
     * @param targetId   内容 id
     * @param viewDate   访问自然日（东八区）
     * @return 1 = 当日首次访问（需要 view_count +1）；0 = 今天已经看过（忽略）
     */
    @Insert("INSERT IGNORE INTO view_record(visitor_id, target_type, target_id, view_date, create_time) "
            + "VALUES(#{visitorId}, #{targetType}, #{targetId}, #{viewDate}, NOW())")
    int insertIgnore(@Param("visitorId") String visitorId,
                     @Param("targetType") String targetType,
                     @Param("targetId") Long targetId,
                     @Param("viewDate") LocalDate viewDate);
}
