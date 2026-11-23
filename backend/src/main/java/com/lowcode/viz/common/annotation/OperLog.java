package com.lowcode.viz.common.annotation;

import com.lowcode.viz.common.enums.BusinessType;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解：标注在 Controller 方法上，由 {@link com.lowcode.viz.module.system.aspect.OperLogAspect}
 * 在方法执行完成后异步/后置写入 sys_oper_log。
 * <p>密码类参数会被替换为 ******，参数与响应均截断 2000 字符。</p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OperLog {

    /** 模块标题，如「数据源管理」 */
    String title();

    /** 业务类型 */
    BusinessType type() default BusinessType.OTHER;
}
