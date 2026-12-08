package com.comeoften.ops.job;

import com.comeoften.content.service.SensitiveWordService;
import com.comeoften.framework.job.JobLock;
import com.comeoften.framework.job.JobResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 敏感词库版本兜底：广播丢失时，最多一个间隔内把新版本拉起来。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SensitiveWordReloadJob {

    public static final String JOB_NAME = "sensitive-word-reload";

    private final SensitiveWordService sensitiveWordService;

    @JobLock(key = JOB_NAME, ttlSeconds = 30)
    public JobResult reload() {
        boolean changed = sensitiveWordService.reloadIfChanged();
        if (changed) {
            log.info("敏感词库已由兜底任务刷新");
        }
        return JobResult.executed(JOB_NAME, changed ? 1 : 0);
    }
}
