package com.comeoften.module.points.converter;

import com.comeoften.module.points.entity.MemberLevel;
import com.comeoften.module.points.vo.MemberLevelVO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.factory.Mappers;

/**
 * 等级同字段映射，仅主键字段名不同（id → levelId）。
 * 多源合并与账户零值兜底见 PointsAssembler。
 */
@Mapper
public interface PointsConverter {

    PointsConverter INSTANCE = Mappers.getMapper(PointsConverter.class);

    @Mapping(source = "id", target = "levelId")
    MemberLevelVO toLevelVO(MemberLevel level);
}
