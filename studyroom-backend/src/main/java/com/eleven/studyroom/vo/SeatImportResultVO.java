package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * CSV 导入座位结果（契约 B23，data 为 {@code { "imported": 40, "failed": 0 }}）。
 *
 * <p>{@code failed} 不是「整个请求失败」—— 单行不合法只计失败数，合法行照常入库。
 * 只有文件读不出来、内容为空这类整体性问题才返回 400。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class SeatImportResultVO {

    /** 成功入库（含复活软删座位）的行数 */
    private Integer imported;

    /** 因格式非法、编号重复等原因被跳过的行数 */
    private Integer failed;
}
