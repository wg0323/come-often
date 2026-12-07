package com.comeoften.common.util;

import cn.hutool.core.bean.BeanUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 同名字段对象拷贝。业务代码统一走这里，不直接调用 Spring 或 Apache 的 BeanUtils。
 */
public final class BeanUtils {

    private BeanUtils() {
    }

    /**
     * 按同名字段拷贝为新对象，源对象为 null 时返回 null。
     */
    public static <S, T> T toBean(S source, Class<T> targetClass) {
        if (source == null) {
            return null;
        }
        return BeanUtil.toBean(source, targetClass);
    }

    /**
     * 按同名字段拷贝后执行补充赋值，用于拷贝后仍需派生字段的场景。
     */
    public static <S, T> T toBean(S source, Class<T> targetClass, Consumer<T> peek) {
        T target = toBean(source, targetClass);
        if (target != null && peek != null) {
            peek.accept(target);
        }
        return target;
    }

    /**
     * 集合批量转换，保持原顺序。
     */
    public static <S, T> List<T> toBean(List<S> source, Class<T> targetClass) {
        if (source == null) {
            return null;
        }
        List<T> list = new ArrayList<>(source.size());
        for (S item : source) {
            list.add(toBean(item, targetClass));
        }
        return list;
    }
}
