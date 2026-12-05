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
 * 类型 | 格式 | 示例
 * --- | --- | ---
 * 日期 | yyyy-MM-dd | 2026-11-22
 * 时间（时分） | HH:mm | 08:00
 * 日期时间 | yyyy-MM-dd'T'HH:mm:ss | 2026-11-21T09:23:00
 *
 * 为什么必须配这一层：application.yml 里的 spring.jackson.date-format
 * 只作用于 java.util.Date，对 LocalDateTime/LocalDate/LocalTime 无效。
 * 不配的话 LocalTime 会输出 "08:00:00"（多出的秒）甚至被序列化成数组，
 * 与契约不符，前端时段控件会解析失败。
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
