package com.comeoften.module.auth.converter;

import com.comeoften.module.auth.entity.SysMenu;
import com.comeoften.module.auth.vo.MenuVO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.factory.Mappers;

/**
 * 菜单字段名不同的等价映射（menuName → name、menuType → type）。
 * 多源合并与手机号脱敏属于非等价映射，见 AuthAssembler。
 */
@Mapper
public interface AuthConverter {

    AuthConverter INSTANCE = Mappers.getMapper(AuthConverter.class);

    @Mapping(source = "menuName", target = "name")
    @Mapping(source = "menuType", target = "type")
    MenuVO toMenuVO(SysMenu menu);
}
