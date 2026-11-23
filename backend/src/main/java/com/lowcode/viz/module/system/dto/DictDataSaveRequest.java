package com.lowcode.viz.module.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 字典数据新增/修改请求。
 */
@Getter
@Setter
public class DictDataSaveRequest {

    @NotBlank(message = "字典类型不能为空")
    @Size(max = 100, message = "字典类型长度不能超过 100")
    private String dictType;

    @NotBlank(message = "字典标签不能为空")
    @Size(max = 100, message = "字典标签长度不能超过 100")
    private String dictLabel;

    @NotBlank(message = "字典键值不能为空")
    @Size(max = 100, message = "字典键值长度不能超过 100")
    private String dictValue;

    private Integer dictSort;

    /** 空 / success / info / warning / danger */
    @Pattern(regexp = "^(success|info|warning|danger)?$", message = "标签样式只能为 success/info/warning/danger 或留空")
    private String tagType;

    private Integer status;

    @Size(max = 255, message = "备注长度不能超过 255")
    private String remark;
}
