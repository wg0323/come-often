package com.comeoften.content.service;

import com.comeoften.common.PageResult;
import com.comeoften.content.dto.SensitiveWordSaveDTO;
import com.comeoften.content.util.SensitiveWordHit;
import com.comeoften.content.vo.SensitiveWordStatusVO;
import com.comeoften.content.vo.SensitiveWordVO;

/**
 * 敏感词库：检查、词条维护与发布。词条保存不等于生效，需显式发布才更新线上快照。
 */
public interface SensitiveWordService {

    /**
     * 检查内容。总开关关闭或内容为空时直接放行。
     */
    SensitiveWordHit check(String content);

    PageResult<SensitiveWordVO> page(int current, int size, String keyword, String action);

    Long save(SensitiveWordSaveDTO dto);

    void delete(Long id);

    /**
     * 发布当前词表，版本 +1，并广播新版本。返回新版本号。
     */
    long publish();

    /**
     * 比对数据库版本，不一致时重建快照。返回是否重建。
     */
    boolean reloadIfChanged();

    SensitiveWordStatusVO status();
}
