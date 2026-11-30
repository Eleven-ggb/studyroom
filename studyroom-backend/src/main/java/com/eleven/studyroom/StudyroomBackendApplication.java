package com.eleven.studyroom;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 应用入口。
 *
 * <p>{@code @EnableScheduling} 为预约状态推进任务（{@code ReservationSettleTask}）开启调度：
 * 爽约释放 {@code 0 → 3}、签到结单 {@code 4 → 1}。没有它 {@code @Scheduled} 只是普通注解，
 * 任务永远不会触发 —— 表现为「时段结束后座位一直不释放、已签到永远不结单」。
 * 单实例部署下无需分布式调度；若将来多实例，须改为带分布式锁或改用调度平台，
 * 否则同一批数据会被并发更新（SQL 本身幂等，但仍会重复写日志）。</p>
 */
@EnableScheduling
@SpringBootApplication
public class StudyroomBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(StudyroomBackendApplication.class, args);

	}

}
