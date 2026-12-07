package com.comeoften.store.converter;

import com.comeoften.store.entity.StoreTable;
import com.comeoften.store.vo.StoreVO;
import org.mapstruct.Mapper;
import org.mapstruct.factory.Mappers;

/**
 * 桌台同字段等价映射。门店与营业时间的文案派生见 StoreAssembler。
 */
@Mapper
public interface StoreConverter {

    StoreConverter INSTANCE = Mappers.getMapper(StoreConverter.class);

    StoreVO.StoreTableVO toTableVO(StoreTable table);
}
