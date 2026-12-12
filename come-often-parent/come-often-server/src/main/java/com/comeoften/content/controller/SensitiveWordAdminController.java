package com.comeoften.content.controller;

import com.comeoften.common.PageResult;
import com.comeoften.common.Result;
import com.comeoften.content.dto.SensitiveWordSaveDTO;
import com.comeoften.content.service.SensitiveWordService;
import com.comeoften.content.vo.SensitiveWordStatusVO;
import com.comeoften.content.vo.SensitiveWordVO;
import com.comeoften.framework.security.RequirePerm;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * PC 后台内容安全：敏感词维护与发布。词条保存后需发布才会影响线上检查。
 */
@Tag(name = "PC 后台-内容安全", description = "敏感词 CRUD、词库发布与版本状态")
@RestController
@RequestMapping("/api/admin/content/sensitive-word")
@RequiredArgsConstructor
public class SensitiveWordAdminController {

    private final SensitiveWordService sensitiveWordService;

    @Operation(summary = "敏感词分页", description = "按词条、处置动作过滤")
    @ApiResponse(responseCode = "200", description = "返回分页结果")
    @RequirePerm("content:manage")
    @GetMapping("/page")
    public Result<PageResult<SensitiveWordVO>> page(
            @Parameter(description = "当前页，从 1 开始") @RequestParam(defaultValue = "1") Long current,
            @Parameter(description = "每页条数") @RequestParam(defaultValue = "10") Long size,
            @Parameter(description = "词条关键词") @RequestParam(required = false) String keyword,
            @Parameter(description = "处置动作：BLOCK/REVIEW/ALLOW") @RequestParam(required = false) String action) {
        return Result.ok(sensitiveWordService.page(current.intValue(), size.intValue(), keyword, action));
    }

    @Operation(summary = "新增或编辑敏感词", description = "词条保存后需调用发布接口才生效")
    @ApiResponse(responseCode = "200", description = "返回词条 ID")
    @RequirePerm("content:manage")
    @PostMapping
    public Result<Long> save(@Valid @RequestBody SensitiveWordSaveDTO dto) {
        return Result.ok(sensitiveWordService.save(dto));
    }

    @Operation(summary = "删除敏感词", description = "逻辑删除，发布后生效")
    @ApiResponse(responseCode = "200", description = "删除成功")
    @RequirePerm("content:manage")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@Parameter(description = "词条 ID") @PathVariable Long id) {
        sensitiveWordService.delete(id);
        return Result.ok();
    }

    @Operation(summary = "发布词库", description = "版本 +1，广播各节点重建快照")
    @ApiResponse(responseCode = "200", description = "返回新版本号")
    @RequirePerm("content:manage")
    @PostMapping("/publish")
    public Result<Long> publish() {
        return Result.ok(sensitiveWordService.publish());
    }

    @Operation(summary = "手动重载词库", description = "版本不一致时重建，一致则返回 false")
    @ApiResponse(responseCode = "200", description = "返回是否重建")
    @RequirePerm("content:manage")
    @PostMapping("/reload")
    public Result<Boolean> reload() {
        return Result.ok(sensitiveWordService.reloadIfChanged());
    }

    @Operation(summary = "词库状态", description = "当前生效版本、DB 版本、词条数与构建时间")
    @ApiResponse(responseCode = "200", description = "返回状态")
    @RequirePerm("content:manage")
    @GetMapping("/status")
    public Result<SensitiveWordStatusVO> status() {
        return Result.ok(sensitiveWordService.status());
    }
}
