package com.lowcode.viz.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.module.system.entity.SysMenu;
import com.lowcode.viz.module.system.entity.SysRole;
import com.lowcode.viz.module.system.entity.SysRoleMenu;
import com.lowcode.viz.module.system.mapper.SysMenuMapper;
import com.lowcode.viz.module.system.mapper.SysRoleMapper;
import com.lowcode.viz.module.system.mapper.SysRoleMenuMapper;
import com.lowcode.viz.module.system.vo.MenuNodeVO;
import com.lowcode.viz.security.AuthCache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 菜单服务：全量菜单树、角色菜单授权。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MenuService {

    private static final String ROLE_ADMIN = "ADMIN";

    private final SysMenuMapper menuMapper;

    private final SysRoleMapper roleMapper;

    private final SysRoleMenuMapper roleMenuMapper;

    private final AuthCache authCache;

    /**
     * 全量菜单树：按 sort、id 升序，parentId 为 0 或父节点不存在的节点作为根。
     */
    public List<MenuNodeVO> tree() {
        List<SysMenu> menus = menuMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                .orderByAsc(SysMenu::getSort)
                .orderByAsc(SysMenu::getId));
        Map<Long, MenuNodeVO> nodeMap = menus.stream()
                .collect(Collectors.toMap(SysMenu::getId, this::toNode, (a, b) -> a, LinkedHashMap::new));
        List<MenuNodeVO> roots = new ArrayList<>();
        for (MenuNodeVO node : nodeMap.values()) {
            MenuNodeVO parent = node.getParentId() == null ? null : nodeMap.get(node.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.getChildren().add(node);
            }
        }
        return roots;
    }

    /** 角色已授权的菜单 id 列表（不含父节点补全，仅库中实际记录） */
    public List<Long> roleMenuIds(Long roleId) {
        requireRole(roleId);
        return roleMenuMapper.selectList(new LambdaQueryWrapper<SysRoleMenu>()
                        .eq(SysRoleMenu::getRoleId, roleId))
                .stream()
                .map(SysRoleMenu::getMenuId)
                .sorted(Comparator.naturalOrder())
                .toList();
    }

    /**
     * 覆盖式保存角色菜单授权。
     * <p>空数组表示清空；自动补齐缺失的父菜单 id，避免子菜单悬空；ADMIN 角色为内置全量授权，不允许修改。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateRoleMenus(Long roleId, List<Long> menuIds) {
        SysRole role = requireRole(roleId);
        if (ROLE_ADMIN.equalsIgnoreCase(role.getCode())) {
            throw new BusinessException("内置管理员角色拥有全部权限");
        }
        Set<Long> targetIds = new LinkedHashSet<>();
        if (menuIds != null) {
            menuIds.stream().filter(id -> id != null && id > 0).forEach(targetIds::add);
        }
        if (!targetIds.isEmpty()) {
            List<SysMenu> selected = menuMapper.selectBatchIds(targetIds);
            Map<Long, SysMenu> selectedMap = selected.stream()
                    .collect(Collectors.toMap(SysMenu::getId, Function.identity()));
            // 只保留库中真实存在的菜单，并向上补齐父菜单
            Set<Long> resolved = new HashSet<>();
            for (Long menuId : targetIds) {
                SysMenu current = selectedMap.get(menuId);
                int guard = 0;
                while (current != null && guard++ < 10) {
                    resolved.add(current.getId());
                    Long parentId = current.getParentId();
                    if (parentId == null || parentId <= 0) {
                        break;
                    }
                    current = selectedMap.get(parentId);
                    if (current == null) {
                        current = menuMapper.selectById(parentId);
                    }
                }
            }
            targetIds = new LinkedHashSet<>(resolved.stream().sorted().toList());
        }
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, roleId));
        for (Long menuId : targetIds) {
            roleMenuMapper.insert(new SysRoleMenu(roleId, menuId));
        }
        // 授权变更影响一批用户的权限集合，整体失效认证快照
        authCache.evictAll();
        log.info("角色菜单授权更新: roleId={}, menuCount={}", roleId, targetIds.size());
    }

    private SysRole requireRole(Long roleId) {
        SysRole role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BusinessException("角色不存在");
        }
        return role;
    }

    private MenuNodeVO toNode(SysMenu menu) {
        MenuNodeVO node = new MenuNodeVO();
        node.setId(menu.getId());
        node.setParentId(menu.getParentId());
        node.setName(menu.getName());
        node.setPath(menu.getPath());
        node.setPermission(menu.getPerms());
        node.setType(menu.getType());
        node.setSort(menu.getSort());
        node.setVisible(menu.getVisible());
        node.setStatus(menu.getStatus());
        return node;
    }
}
