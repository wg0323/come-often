package com.comeoften.module.auth.converter;

import com.comeoften.module.auth.entity.SysMenu;
import com.comeoften.module.auth.vo.MenuVO;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 菜单字段名不同的等价映射。 */
class AuthConverterTest {

    @Test
    void should_map_menu_fields_when_converting() {
        SysMenu menu = new SysMenu();
        menu.setId(100L);
        menu.setParentId(0L);
        menu.setMenuName("经营看板");
        menu.setMenuType(1);
        menu.setPerm("dashboard:view");
        menu.setPath("/");
        menu.setSort(1);

        MenuVO vo = AuthConverter.INSTANCE.toMenuVO(menu);

        assertThat(vo.getName()).isEqualTo("经营看板");
        assertThat(vo.getPath()).isEqualTo("/");
        assertThat(vo.getPerm()).isEqualTo("dashboard:view");
        assertThat(vo.getType()).isEqualTo(1);
        assertThat(vo.getId()).isEqualTo(100L);
    }
}
