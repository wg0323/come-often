package com.comeoften.content.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;
import com.comeoften.common.PageResult;
import com.comeoften.content.dto.SensitiveWordSaveDTO;
import com.comeoften.content.entity.SensitiveWord;
import com.comeoften.content.entity.SensitiveWordVersion;
import com.comeoften.content.enums.SensitiveWordActionEnum;
import com.comeoften.content.mapper.SensitiveWordMapper;
import com.comeoften.content.mapper.SensitiveWordVersionMapper;
import com.comeoften.content.service.SensitiveWordService;
import com.comeoften.content.util.SensitiveWordEngine;
import com.comeoften.content.util.SensitiveWordHit;
import com.comeoften.content.util.SensitiveWordNormalizer;
import com.comeoften.content.util.SensitiveWordSnapshot;
import com.comeoften.content.vo.SensitiveWordStatusVO;
import com.comeoften.content.vo.SensitiveWordVO;
import com.comeoften.framework.config.SensitiveWordProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import jakarta.annotation.PostConstruct;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 词库快照与发布。读路径只读 {@link AtomicReference} 中的不可变快照；
 * 重建失败时保留旧快照，宁可继续用旧词库也不放行新内容。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SensitiveWordServiceImpl implements SensitiveWordService {

    private static final long VERSION_ROW_ID = 1L;

    private static final String DEFAULT_WORD_RESOURCE = "sensitive-word-default.txt";

    private static final String WORD_SEPARATOR = "\\|";

    private static final String COMMENT_PREFIX = "#";

    private static final int ENABLED = 1;

    private final SensitiveWordMapper sensitiveWordMapper;

    private final SensitiveWordVersionMapper sensitiveWordVersionMapper;

    private final StringRedisTemplate stringRedisTemplate;

    private final SensitiveWordProperties properties;

    private final AtomicReference<SensitiveWordSnapshot> snapshotRef = new AtomicReference<>(
            new SensitiveWordSnapshot(0L, null, SensitiveWordEngine.of(Collections.emptyMap())));

    @PostConstruct
    public void init() {
        if (!properties.isEnabled()) {
            log.warn("内容安全检查已关闭，敏感词库不加载");
            return;
        }
        try {
            long version = currentDbVersion();
            SensitiveWordSnapshot snapshot = buildSnapshot(version);
            snapshotRef.set(snapshot);
            log.info("敏感词库初始化完成 version={} words={}", version, snapshot.getWordCount());
        } catch (Exception e) {
            // 启动期失败保持空快照（放行），与定时任务 fail-open 的口径一致
            log.error("敏感词库初始化失败，内容检查将放行，请检查词条表与默认词库", e);
        }
    }

    @Override
    public SensitiveWordHit check(String content) {
        SensitiveWordSnapshot snapshot = snapshotRef.get();
        if (!properties.isEnabled() || !StringUtils.hasText(content)) {
            return SensitiveWordHit.pass(snapshot.getVersion());
        }
        return snapshot.check(content);
    }

    @Override
    public PageResult<SensitiveWordVO> page(int current, int size, String keyword, String action) {
        IPage<SensitiveWord> result = sensitiveWordMapper.selectPage(new Page<>(current, size),
                new LambdaQueryWrapper<SensitiveWord>()
                        .like(StringUtils.hasText(keyword), SensitiveWord::getWord, keyword)
                        .eq(StringUtils.hasText(action), SensitiveWord::getAction, action)
                        .orderByDesc(SensitiveWord::getUpdateTime)
                        .orderByDesc(SensitiveWord::getId));
        List<SensitiveWordVO> records = new ArrayList<>(result.getRecords().size());
        for (SensitiveWord entity : result.getRecords()) {
            records.add(toVO(entity));
        }
        return PageResult.of(result.getTotal(), result.getCurrent(), result.getSize(), records);
    }

    @Override
    @Transactional
    public Long save(SensitiveWordSaveDTO dto) {
        SensitiveWordActionEnum action = SensitiveWordActionEnum.of(dto.getAction());
        if (action == null) {
            throw new BizException(ErrorCode.SENSITIVE_WORD_OPERATION_FAILED, "处置动作不合法");
        }
        String word = dto.getWord().trim();
        if (SensitiveWordNormalizer.normalize(word).isEmpty()) {
            throw new BizException(ErrorCode.SENSITIVE_WORD_OPERATION_FAILED, "敏感词不能只包含符号");
        }
        SensitiveWord entity = new SensitiveWord();
        entity.setWord(word);
        entity.setAction(action.name());
        entity.setRemark(dto.getRemark() == null ? "" : dto.getRemark().trim());
        entity.setIsEnabled(dto.getIsEnabled() == null ? ENABLED : dto.getIsEnabled());
        try {
            if (dto.getId() == null) {
                sensitiveWordMapper.insert(entity);
            } else {
                entity.setId(dto.getId());
                sensitiveWordMapper.updateById(entity);
            }
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.SENSITIVE_WORD_OPERATION_FAILED, "该词条已存在");
        }
        publishAfterCommit();
        return entity.getId();
    }

    @Override
    @Transactional
    public void delete(Long id) {
        sensitiveWordMapper.deleteById(id);
        publishAfterCommit();
    }

    @Override
    @Transactional
    public synchronized long publish() {        long next = currentDbVersion() + 1;
        SensitiveWordSnapshot nextSnapshot = buildSnapshot(next);
        upsertVersion(next);
        snapshotRef.set(nextSnapshot);
        publishVersion(next);
        log.info("敏感词库已发布 version={} words={}", next, nextSnapshot.getWordCount());
        return next;
    }

    @Override
    public boolean reloadIfChanged() {
        if (!properties.isEnabled()) {
            return false;
        }
        long dbVersion = currentDbVersion();
        SensitiveWordSnapshot current = snapshotRef.get();
        // 版本只增不减：发布事务未提交时兜底任务可能读到旧版本，不能让它把新快照覆盖回旧版本
        if (dbVersion <= current.getVersion()) {
            return false;
        }
        try {
            SensitiveWordSnapshot next = buildSnapshot(dbVersion);
            snapshotRef.set(next);
            log.info("敏感词库热更新完成 version={} words={}", dbVersion, next.getWordCount());
            return true;
        } catch (Exception e) {
            log.error("敏感词库重建失败，继续使用 version={}", current.getVersion(), e);
            return false;
        }
    }

    @Override
    public SensitiveWordStatusVO status() {
        SensitiveWordSnapshot snapshot = snapshotRef.get();
        SensitiveWordStatusVO vo = new SensitiveWordStatusVO();
        vo.setVersion(snapshot.getVersion());
        vo.setDbVersion(currentDbVersion());
        vo.setWordCount(snapshot.getWordCount());
        vo.setBuiltAt(snapshot.getBuiltAt());
        return vo;
    }

    /**
     * 保存/删除在事务提交后自动发布；无事务上下文（如单测直调）则立即发布。
     */
    private void publishAfterCommit() {
        if (!properties.isAutoPublishOnSave()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    autoPublish();
                }
            });
            return;
        }
        autoPublish();
    }

    private void autoPublish() {
        try {
            publish();
        } catch (Exception e) {
            log.error("词条已保存但自动发布失败，可手动发布或等待兜底任务", e);
        }
    }

    private SensitiveWordSnapshot buildSnapshot(long version) {
        List<SensitiveWord> words = sensitiveWordMapper.selectList(new LambdaQueryWrapper<SensitiveWord>()
                .eq(SensitiveWord::getIsEnabled, ENABLED));
        Map<String, SensitiveWordActionEnum> terms = new LinkedHashMap<>();
        // 默认词库作为基线，DB 词条按词覆盖；避免运营加第一个词就把内置兜底词全部顶掉
        if (properties.isLoadDefaultWords()) {
            terms.putAll(loadDefaultWords());
        }
        for (SensitiveWord entity : words) {
            SensitiveWordActionEnum action = SensitiveWordActionEnum.of(entity.getAction());
            if (action != null && StringUtils.hasText(entity.getWord())) {
                terms.put(entity.getWord().trim(), action);
            }
        }
        if (terms.isEmpty()) {
            log.error("敏感词库为空：DB 无启用词条，默认词库也未加载");
        }
        return new SensitiveWordSnapshot(version, LocalDateTime.now(), SensitiveWordEngine.of(terms));
    }

    private Map<String, SensitiveWordActionEnum> loadDefaultWords() {
        Map<String, SensitiveWordActionEnum> terms = new LinkedHashMap<>();
        ClassPathResource resource = new ClassPathResource(DEFAULT_WORD_RESOURCE);
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith(COMMENT_PREFIX)) {
                    continue;
                }
                String[] parts = trimmed.split(WORD_SEPARATOR);
                SensitiveWordActionEnum action = parts.length > 1
                        ? SensitiveWordActionEnum.of(parts[1].trim()) : SensitiveWordActionEnum.REVIEW;
                if (action == null) {
                    action = SensitiveWordActionEnum.REVIEW;
                }
                terms.put(parts[0].trim(), action);
            }
            log.info("已加载默认敏感词库 words={}", terms.size());
        } catch (IOException e) {
            log.error("默认敏感词库读取失败", e);
        }
        return terms;
    }

    private long currentDbVersion() {
        SensitiveWordVersion version = sensitiveWordVersionMapper.selectById(VERSION_ROW_ID);
        return version == null || version.getVersion() == null ? 0L : version.getVersion();
    }

    private void upsertVersion(long version) {
        SensitiveWordVersion entity = new SensitiveWordVersion();
        entity.setId(VERSION_ROW_ID);
        entity.setVersion(version);
        entity.setPublishedAt(LocalDateTime.now());
        if (sensitiveWordVersionMapper.selectById(VERSION_ROW_ID) == null) {
            sensitiveWordVersionMapper.insert(entity);
        } else {
            sensitiveWordVersionMapper.updateById(entity);
        }
    }

    private void publishVersion(long version) {
        try {
            stringRedisTemplate.convertAndSend(properties.getVersionChannel(), String.valueOf(version));
        } catch (Exception e) {
            log.warn("敏感词库版本广播失败，等待兜底任务刷新 version={}", version, e);
        }
    }

    private SensitiveWordVO toVO(SensitiveWord entity) {
        SensitiveWordVO vo = new SensitiveWordVO();
        vo.setId(entity.getId());
        vo.setWord(entity.getWord());
        vo.setAction(entity.getAction());
        vo.setRemark(entity.getRemark());
        vo.setIsEnabled(entity.getIsEnabled());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }
}
