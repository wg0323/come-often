package com.comeoften.common.util;

import cn.hutool.core.bean.BeanUtil;

/**
 * 对象复制工具。主键需要清空时用 {@link #cloneIgnoreId(Object)}，避免手工逐字段搬运。
 */
public final class ObjectUtils {

    private static final String ID_FIELD = "id";

    private ObjectUtils() {
    }

    /**
     * 同类型复制并清空主键，用于把存量实体当新增数据再落库。
     */
    @SuppressWarnings("unchecked")
    public static <T> T cloneIgnoreId(T source) {
        if (source == null) {
            return null;
        }
        T copy = BeanUtil.toBean(source, (Class<T>) source.getClass());
        BeanUtil.setFieldValue(copy, ID_FIELD, null);
        return copy;
    }
}
