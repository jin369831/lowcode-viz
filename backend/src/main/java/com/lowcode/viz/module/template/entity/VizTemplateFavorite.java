package com.lowcode.viz.module.template.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 模板收藏关系（模板 + 用户唯一）。
 */
@Getter
@Setter
@TableName("viz_template_favorite")
public class VizTemplateFavorite {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long templateId;

    private Long userId;

    private LocalDateTime createTime;
}
