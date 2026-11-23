package com.lowcode.viz.module.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 字典类型新增/修改请求。
 */
@Getter
@Setter
public class DictTypeSaveRequest {

    @NotBlank(message = "字典名称不能为空")
    @Size(max = 100, message = "字典名称长度不能超过 100")
    private String dictName;

    /** 只允许字母、数字、下划线 */
    @NotBlank(message = "字典类型不能为空")
    @Size(max = 100, message = "字典类型长度不能超过 100")
    @Pattern(regexp = "^[A-Za-z0-9_]+$", message = "字典类型只能包含字母、数字与下划线")
    private String dictType;

    /** 1-启用，0-停用，默认启用 */
    private Integer status;

    @Size(max = 255, message = "备注长度不能超过 255")
    private String remark;
}
