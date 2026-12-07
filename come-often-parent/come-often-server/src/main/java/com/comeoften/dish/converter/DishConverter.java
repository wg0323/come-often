package com.comeoften.dish.converter;

import com.comeoften.dish.entity.DishAddon;
import com.comeoften.dish.entity.DishImage;
import com.comeoften.dish.entity.DishSpecOption;
import com.comeoften.dish.vo.DishDetailVO;
import org.mapstruct.Mapper;
import org.mapstruct.factory.Mappers;

/**
 * 菜品同名字段的等价映射。派生字段与规则判断见 DishAssembler。
 */
@Mapper
public interface DishConverter {

    DishConverter INSTANCE = Mappers.getMapper(DishConverter.class);

    DishDetailVO.ImageVO toImageVO(DishImage image);

    DishDetailVO.SpecOptionVO toSpecOptionVO(DishSpecOption option);

    DishDetailVO.AddonVO toAddonVO(DishAddon addon);
}
