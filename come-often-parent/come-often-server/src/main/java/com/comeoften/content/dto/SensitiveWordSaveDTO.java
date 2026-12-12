package com.comeoften.content.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.Serializable;

/**
 * 新增或编辑敏感词。词条保存后需要发布才会影响线上检查。
 */
@Data
@Schema(description = "敏感词保存入参")
public class SensitiveWordSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "主键，编辑时必填")
    private Long id;

    @NotBlank(message = "敏感词不能为空")
    @Size(max = 64, message = "敏感词最多 64 字")
    @Schema(description = "敏感词", required = true)
    private String word;

    @NotBlank(message = "处置动作不能为空")
    @Pattern(regexp = "BLOCK|REVIEW|ALLOW", message = "处置动作只能是 BLOCK/REVIEW/ALLOW")
    @Schema(description = "处置动作：BLOCK/REVIEW/ALLOW", required = true)
    private String action;

    @Size(max = 128, message = "备注最多 128 字")
    @Schema(description = "备注/来源")
    private String remark;

    @Schema(description = "是否启用：1 启用，0 停用")
    private Integer isEnabled;
}
