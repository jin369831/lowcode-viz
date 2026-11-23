package com.lowcode.viz.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.lowcode.viz.security.SecurityUtils;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 审计字段自动填充：create_by / create_time / update_by / update_time。
 * <p>创建人、更新人取当前登录用户名；匿名操作（如登录后未带 token 的系统任务）填 system。</p>
 */
@Component
public class AuditMetaObjectHandler implements MetaObjectHandler {

    private static final String ANONYMOUS = "system";

    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now();
        String operator = SecurityUtils.getCurrentUsername().orElse(ANONYMOUS);
        strictInsertFill(metaObject, "createBy", String.class, operator);
        strictInsertFill(metaObject, "createTime", LocalDateTime.class, now);
        strictInsertFill(metaObject, "updateBy", String.class, operator);
        strictInsertFill(metaObject, "updateTime", LocalDateTime.class, now);
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        String operator = SecurityUtils.getCurrentUsername().orElse(ANONYMOUS);
        strictUpdateFill(metaObject, "updateBy", String.class, operator);
        strictUpdateFill(metaObject, "updateTime", LocalDateTime.class, LocalDateTime.now());
    }
}
