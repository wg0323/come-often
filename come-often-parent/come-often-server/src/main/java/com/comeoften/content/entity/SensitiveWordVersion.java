package com.comeoften.content.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 词库发布版本，单行表（id 固定 1）。词条改动只有在发布后才会对线上检查生效。
 */
@Data
@TableName("sensitive_word_version")
@Schema(description = "敏感词库版本")
public class SensitiveWordVersion implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long version;

    private LocalDateTime publishedAt;

    private LocalDateTime updateTime;
}
