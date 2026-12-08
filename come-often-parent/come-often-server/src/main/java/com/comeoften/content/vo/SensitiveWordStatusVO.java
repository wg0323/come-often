package com.comeoften.content.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@Schema(description = "敏感词库状态")
public class SensitiveWordStatusVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "当前生效版本")
    private Long version;

    @Schema(description = "数据库中的最新发布版本")
    private Long dbVersion;

    @Schema(description = "当前快照词条数")
    private Integer wordCount;

    @Schema(description = "快照构建时间")
    private LocalDateTime builtAt;
}
