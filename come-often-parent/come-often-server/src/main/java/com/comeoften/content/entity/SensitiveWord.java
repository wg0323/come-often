package com.comeoften.content.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 敏感词条。action 决定命中后的处置：BLOCK 拒收、REVIEW 转人工、ALLOW 白名单。
 */
@Data
@TableName("sensitive_word")
@Schema(description = "敏感词条")
public class SensitiveWord implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String word;

    private String action;

    private String remark;

    private Integer isEnabled;

    private Integer isDeleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
