package com.lowcode.viz.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.module.system.dto.RoleCreateRequest;
import com.lowcode.viz.module.system.dto.RoleUpdateRequest;
import com.lowcode.viz.module.system.entity.SysRole;
import com.lowcode.viz.module.system.entity.SysRoleMenu;
import com.lowcode.viz.module.system.entity.SysUserRole;
import com.lowcode.viz.module.system.mapper.SysRoleMapper;
import com.lowcode.viz.module.system.mapper.SysRoleMenuMapper;
import com.lowcode.viz.module.system.mapper.SysUserRoleMapper;
import com.lowcode.viz.module.system.vo.RoleOptionVO;
import com.lowcode.viz.module.system.vo.RoleVO;
import com.lowcode.viz.security.AuthCache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 系统角色服务。
 * <p>内置角色（builtin=1）不可删除、不可修改编码；仍被用户引用的角色不可删除。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysRoleService {

    private final SysRoleMapper roleMapper;

    private final SysUserRoleMapper userRoleMapper;

    private final SysRoleMenuMapper roleMenuMapper;

    private final AuthCache authCache;

    /** 全量角色列表 */
    public List<RoleVO> listAll() {
        return roleMapper.selectList(new LambdaQueryWrapper<SysRole>().orderByAsc(SysRole::getId))
                .stream()
                .map(this::toVO)
                .toList();
    }

    /** 角色下拉选项（登录即可访问） */
    public List<RoleOptionVO> options() {
        return roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                        .eq(SysRole::getStatus, 1)
                        .orderByAsc(SysRole::getId))
                .stream()
                .map(role -> new RoleOptionVO(role.getId(), role.getCode(), role.getName()))
                .toList();
    }

    /** 新增角色：编码唯一，非内置 */
    public RoleVO create(RoleCreateRequest request) {
        Long count = roleMapper.selectCount(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getCode, request.getCode()));
        if (count != null && count > 0) {
            throw new BusinessException("角色编码已存在");
        }
        SysRole role = new SysRole();
        role.setCode(request.getCode());
        role.setName(request.getName());
        role.setDescription(request.getDescription());
        role.setBuiltin(0);
        role.setStatus(1);
        roleMapper.insert(role);
        log.info("新增角色: id={}, code={}", role.getId(), role.getCode());
        return toVO(requireRole(role.getId()));
    }

    /** 编辑角色：仅允许修改名称、描述、状态 */
    public RoleVO update(Long id, RoleUpdateRequest request) {
        SysRole role = requireRole(id);
        role.setName(request.getName());
        role.setDescription(request.getDescription());
        if (request.getStatus() != null) {
            role.setStatus(request.getStatus());
        }
        roleMapper.updateById(role);
        // 角色状态 / 名称变更影响该角色下所有用户，整体失效认证快照
        authCache.evictAll();
        return toVO(requireRole(id));
    }

    /** 删除角色：内置角色或仍被用户引用时拒绝 */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SysRole role = requireRole(id);
        if (role.getBuiltin() != null && role.getBuiltin() == 1) {
            throw new BusinessException("内置角色不允许删除");
        }
        Long used = userRoleMapper.selectCount(new LambdaQueryWrapper<SysUserRole>()
                .eq(SysUserRole::getRoleId, id));
        if (used != null && used > 0) {
            throw new BusinessException("角色已被用户引用，无法删除");
        }
        roleMapper.deleteById(id);
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, id));
        authCache.evictAll();
        log.info("删除角色: id={}, code={}", id, role.getCode());
    }

    private SysRole requireRole(Long id) {
        SysRole role = roleMapper.selectById(id);
        if (role == null) {
            throw new BusinessException("角色不存在");
        }
        return role;
    }

    private RoleVO toVO(SysRole role) {
        RoleVO vo = new RoleVO();
        vo.setId(role.getId());
        vo.setCode(role.getCode());
        vo.setName(role.getName());
        vo.setDescription(role.getDescription());
        vo.setBuiltin(role.getBuiltin() != null && role.getBuiltin() == 1);
        vo.setStatus(role.getStatus());
        vo.setCreateTime(role.getCreateTime());
        return vo;
    }
}
