package com.comeoften.content.service.impl;

import com.comeoften.content.dto.SensitiveWordSaveDTO;
import com.comeoften.content.entity.SensitiveWord;
import com.comeoften.content.entity.SensitiveWordVersion;
import com.comeoften.content.enums.SensitiveWordActionEnum;
import com.comeoften.content.mapper.SensitiveWordMapper;
import com.comeoften.content.mapper.SensitiveWordVersionMapper;
import com.comeoften.content.util.SensitiveWordHit;
import com.comeoften.framework.config.SensitiveWordProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 词库发布、版本比对与重建失败保留旧快照。 */
@ExtendWith(MockitoExtension.class)
class SensitiveWordServiceImplTest {

    @Mock
    private SensitiveWordMapper sensitiveWordMapper;

    @Mock
    private SensitiveWordVersionMapper sensitiveWordVersionMapper;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Spy
    private SensitiveWordProperties properties = new SensitiveWordProperties();

    @InjectMocks
    private SensitiveWordServiceImpl sensitiveWordService;

    private final AtomicLong dbVersion = new AtomicLong(0L);

    @BeforeEach
    void setUp() {
        properties.setLoadDefaultWords(false);
        sensitiveWordMapperStub("赌博", "BLOCK");
    }

    @Test
    void should_publish_next_version_and_broadcast_when_publishing() {
        dbVersion.set(3L);
        when(sensitiveWordVersionMapper.selectById(1L)).thenReturn(versionRow(3L));

        long published = sensitiveWordService.publish();

        assertThat(published).isEqualTo(4L);
        verify(stringRedisTemplate).convertAndSend(properties.getVersionChannel(), "4");
        assertThat(sensitiveWordService.status().getVersion()).isEqualTo(4L);
        assertThat(sensitiveWordService.status().getWordCount()).isEqualTo(1);
    }

    @Test
    void should_rebuild_only_once_when_version_is_unchanged() {
        dbVersion.set(5L);
        when(sensitiveWordVersionMapper.selectById(1L)).thenReturn(versionRow(5L));

        assertThat(sensitiveWordService.reloadIfChanged()).isTrue();
        assertThat(sensitiveWordService.reloadIfChanged()).isFalse();

        verify(sensitiveWordMapper, times(1)).selectList(any());
        assertThat(sensitiveWordService.status().getVersion()).isEqualTo(5L);
    }

    @Test
    void should_not_downgrade_when_db_version_reads_older() {
        dbVersion.set(5L);
        when(sensitiveWordVersionMapper.selectById(1L)).thenReturn(versionRow(5L));
        sensitiveWordService.reloadIfChanged();

        when(sensitiveWordVersionMapper.selectById(1L)).thenReturn(versionRow(4L));

        assertThat(sensitiveWordService.reloadIfChanged()).isFalse();
        assertThat(sensitiveWordService.status().getVersion()).isEqualTo(5L);
    }

    @Test
    void should_keep_old_snapshot_when_rebuild_fails() {
        dbVersion.set(5L);
        when(sensitiveWordVersionMapper.selectById(1L)).thenReturn(versionRow(5L));
        sensitiveWordService.reloadIfChanged();

        dbVersion.set(6L);
        when(sensitiveWordVersionMapper.selectById(1L)).thenReturn(versionRow(6L));
        when(sensitiveWordMapper.selectList(any())).thenThrow(new IllegalStateException("db down"));

        assertThat(sensitiveWordService.reloadIfChanged()).isFalse();
        assertThat(sensitiveWordService.status().getVersion()).isEqualTo(5L);
        assertThat(sensitiveWordService.check("赌博").isBlocked()).isTrue();
    }

    @Test
    void should_block_when_word_hit_after_rebuild() {
        dbVersion.set(2L);
        when(sensitiveWordVersionMapper.selectById(1L)).thenReturn(versionRow(2L));
        sensitiveWordService.reloadIfChanged();

        SensitiveWordHit hit = sensitiveWordService.check("这里有赌博内容");

        assertThat(hit.isBlocked()).isTrue();
        assertThat(hit.getWords()).contains("赌博");
    }

    @Test
    void should_pass_when_switch_is_off() {
        properties.setEnabled(false);

        assertThat(sensitiveWordService.check("赌博").getAction()).isNull();
        verify(sensitiveWordMapper, never()).selectList(any());
    }

    @Test
    void should_auto_publish_when_saving_word() {
        when(sensitiveWordVersionMapper.selectById(1L)).thenReturn(versionRow(1L));
        when(sensitiveWordMapper.insert(any(SensitiveWord.class))).thenReturn(1);

        sensitiveWordService.save(newSaveDTO("自动发布词"));

        verify(stringRedisTemplate).convertAndSend(properties.getVersionChannel(), "2");
        assertThat(sensitiveWordService.status().getVersion()).isEqualTo(2L);
    }

    @Test
    void should_not_auto_publish_when_switch_is_off() {
        properties.setAutoPublishOnSave(false);
        when(sensitiveWordMapper.insert(any(SensitiveWord.class))).thenReturn(1);

        sensitiveWordService.save(newSaveDTO("手动发布词"));

        verify(stringRedisTemplate, never()).convertAndSend(anyString(), anyString());
    }

    private SensitiveWordSaveDTO newSaveDTO(String word) {
        SensitiveWordSaveDTO dto = new SensitiveWordSaveDTO();
        dto.setWord(word);
        dto.setAction(SensitiveWordActionEnum.BLOCK.name());
        dto.setIsEnabled(1);
        return dto;
    }

    @Test
    void should_load_default_words_when_db_is_empty() {
        properties.setLoadDefaultWords(true);
        when(sensitiveWordMapper.selectList(any())).thenReturn(Collections.emptyList());
        dbVersion.set(1L);
        when(sensitiveWordVersionMapper.selectById(1L)).thenReturn(versionRow(1L));

        sensitiveWordService.reloadIfChanged();

        assertThat(sensitiveWordService.status().getWordCount()).isGreaterThan(1);
        assertThat(sensitiveWordService.check("赌博").isBlocked()).isTrue();
    }

    @Test
    void should_keep_default_words_when_db_has_entries() {
        properties.setLoadDefaultWords(true);
        dbVersion.set(1L);
        when(sensitiveWordVersionMapper.selectById(1L)).thenReturn(versionRow(1L));

        sensitiveWordService.reloadIfChanged();

        assertThat(sensitiveWordService.status().getWordCount()).isGreaterThan(1);
        assertThat(sensitiveWordService.check("这里有赌博内容").isBlocked()).isTrue();
    }

    private void sensitiveWordMapperStub(String word, String action) {
        SensitiveWord entity = new SensitiveWord();
        entity.setId(1L);
        entity.setWord(word);
        entity.setAction(SensitiveWordActionEnum.of(action).name());
        entity.setIsEnabled(1);
        lenient().when(sensitiveWordMapper.selectList(any())).thenReturn(Collections.singletonList(entity));
    }

    private SensitiveWordVersion versionRow(long version) {
        SensitiveWordVersion row = new SensitiveWordVersion();
        row.setId(1L);
        row.setVersion(version);
        return row;
    }
}
