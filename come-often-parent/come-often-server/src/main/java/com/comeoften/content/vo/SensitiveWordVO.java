package com.comeoften.content.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@Schema(description = "敏感词条")
public class SensitiveWordVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "主键")
    private Long id;

    @Schema(description = "敏感词")
    private String word;

    @Schema(description = "处置动作：BLOCK/REVIEW/ALLOW")
    private String action;

    @Schema(description = "备注/来源")
    private String remark;

    @Schema(description = "是否启用：1 启用，0 停用")
    private Integer isEnabled;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
