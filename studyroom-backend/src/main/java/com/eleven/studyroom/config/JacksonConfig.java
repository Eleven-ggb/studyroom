package com.eleven.studyroom.config;

import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalTimeSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * 全局 JSON 时间格式 —— 对齐接口文档 2.7：
 *
 * <table border="1">
 *   <tr><th>类型</th><th>格式</th><th>示例</th></tr>
 *   <tr><td>日期</td><td>yyyy-MM-dd</td><td>2026-11-22</td></tr>
 *   <tr><td>时间（时分）</td><td>HH:mm</td><td>08:00</td></tr>
 *   <tr><td>日期时间</td><td>yyyy-MM-dd'T'HH:mm:ss</td><td>2026-11-21T09:23:00</td></tr>
 * </table>
 *
 * <p><b>为什么必须配这一层：</b>application.yml 里的 {@code spring.jackson.date-format}
 * 只作用于 {@code java.util.Date}，对 {@code LocalDateTime/LocalDate/LocalTime} 无效。
 * 不配的话 LocalTime 会输出 {@code "08:00:00"}（多出的秒）甚至被序列化成数组，
 * 与契约不符，前端时段控件会解析失败。</p>
 */
@Configuration
public class JacksonConfig {

    /** 日期时间：带 T 分隔符，无时区后缀（契约 2.7） */
    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd'T'HH:mm:ss";
    /** 日期 */
    public static final String DATE_PATTERN = "yyyy-MM-dd";
    /** 时分 */
    public static final String TIME_PATTERN = "HH:mm";

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern(DATE_TIME_PATTERN);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern(DATE_PATTERN);
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern(TIME_PATTERN);

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jsr310Customizer() {
        return builder -> {
            builder.serializerByType(LocalDateTime.class, new LocalDateTimeSerializer(DATE_TIME_FORMATTER));
            builder.deserializerByType(LocalDateTime.class, new LocalDateTimeDeserializer(DATE_TIME_FORMATTER));

            builder.serializerByType(LocalDate.class, new LocalDateSerializer(DATE_FORMATTER));
            builder.deserializerByType(LocalDate.class, new LocalDateDeserializer(DATE_FORMATTER));

            builder.serializerByType(LocalTime.class, new LocalTimeSerializer(TIME_FORMATTER));
            builder.deserializerByType(LocalTime.class, new LocalTimeDeserializer(TIME_FORMATTER));
        };
    }
}
