package com.eleven.studyroom.service.support;

import com.eleven.studyroom.mapper.ViewRecordMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 浏览计数闸门 —— 阅读量 +1 的唯一入口（契约 2.8）。
 *
 * <p>C21（资讯详情）和 C24（帖子详情）是两条完全不同的链路，但防刷规则必须一字不差：
 * 「同一访客 + 同一内容 + 同一自然日只计一次」。规则写两遍，早晚出现
 * 「资讯防住了、帖子没防住」这种只在一个接口上复现的诡异问题。</p>
 *
 * <p>实现上只做一件事：把「是否当日首次」交给
 * {@link ViewRecordMapper#insertIgnore} 的唯一索引裁决，返回 true 才让调用方去 +1。</p>
 *
 * <p><b>为什么把「+1」留在调用方而不是这里：</b>帖子和资讯是两张表、两个 Mapper，
 * 闸门只管判定，具体加哪张表由业务侧决定，避免这里引入 Post/News 的双向依赖。</p>
 */
@Slf4j
@Component
public class ViewCounter {

    /** 业务时区，与预约规则保持一致（不依赖运行环境默认时区） */
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    /** view_record.target_type 中帖子的取值 */
    public static final String TARGET_POST = "post";
    /** view_record.target_type 中资讯的取值 */
    public static final String TARGET_NEWS = "news";

    @Autowired
    private ViewRecordMapper viewRecordMapper;

    /**
     * 记录一次访问。
     *
     * @return true = 该访客今天第一次看这条内容（调用方应执行 view_count + 1）
     */
    public boolean recordOnce(String visitorId, String targetType, Long targetId) {
        int affected = viewRecordMapper.insertIgnore(visitorId, targetType, targetId,
                LocalDate.now(ZONE));
        if (affected == 1) {
            return true;
        }
        log.debug("[浏览] 当日已访问过，不再计数 visitor={} target={}#{}", visitorId, targetType, targetId);
        return false;
    }
}
