package com.eleven.studyroom.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 配置。
 *
 * <p>本类只做两件事：</p>
 * <ol>
 *   <li>注册插件链（分页 + 乐观锁），<b>插件顺序不能颠倒</b>：
 *       官方建议「多租户/动态表名 → 分页/乐观锁 → 防全表更新删」，
 *       分页必须在乐观锁之前，否则 UPDATE 语句可能被分页拦截器干扰。</li>
 *   <li>扫描 Mapper 接口，避免每个接口都写 {@code @Mapper}。</li>
 * </ol>
 *
 * <p><b>逻辑删除</b>不在此处配置：由 application.yml 的
 * {@code mybatis-plus.global-config.db-config.logic-delete-field} + 实体字段上的
 * {@code @TableLogic} 共同生效（Room / Seat 两张表）。</p>
 *
 * <p><b>关于乐观锁：</b>插件已注册，但当前 DDL 的 17 张表<b>没有任何 version 列</b>
 * （user/admin 上的 {@code token_version} 是 JWT 吊销版本号，语义完全不同，不能复用）。
 * 因此实体里没有 {@code @Version} 字段 —— 若强行加，MyBatis-Plus 会把 version 写进
 * INSERT/UPDATE 语句，直接报 Unknown column。等后续 DDL 增加 version 列后，
 * 只需在实体上加 {@code @Version} 即可生效，无需再改本类。</p>
 */
@Configuration
@MapperScan("com.eleven.studyroom.mapper")
public class MybatisPlusConfig {

    /**
     * 插件链：分页 → 乐观锁。
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();

        // ---------- 分页插件 ----------
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.MYSQL);
        // 契约 2.6：pageSize 最大 100，超限按 100 静默归一化（不报错）
        pagination.setMaxLimit(100L);
        // 契约 2.6：请求页超总页数时仍返回 code=1、total 实际条数、rows=[]，
        // 故必须关闭「溢出回第一页」的默认行为
        pagination.setOverflow(false);
        interceptor.addInnerInterceptor(pagination);

        // ---------- 乐观锁插件 ----------
        // 仅对标注 @Version 的实体字段生效；当前实体无该字段，属「预埋」，不影响现有 SQL
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());

        return interceptor;
    }
}
