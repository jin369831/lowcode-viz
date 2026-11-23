package com.lowcode.viz.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lowcode.viz.module.system.entity.SysUser;
import com.lowcode.viz.module.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 系统用户服务（脚手架阶段仅提供查询）。
 */
@Service
@RequiredArgsConstructor
public class SysUserService {

    private final SysUserMapper sysUserMapper;

    /** 查询全部未删除用户；逻辑删除条件由 MyBatis-Plus 依据 @TableLogic 自动拼装 */
    public List<SysUser> listAll() {
        return sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .orderByAsc(SysUser::getId));
    }
}
