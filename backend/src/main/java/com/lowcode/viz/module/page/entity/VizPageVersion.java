package com.lowcode.viz.module.page.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lowcode.viz.common.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 页面发布版本实体：保存发布时刻的整页快照。
 * <p>snapshot_json 结构：{@code {page:{id,name,description,canvasJson}, components:[...]}}，
 * 由后端按数据库当前数据生成，不信任前端传参。</p>
 */
@Getter
@Setter
@TableName("viz_page_version")
public class VizPageVersion extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long pageId;

    /** 页面内递增版本号，从 1 开始 */
    private Integer versionNo;

    /** 发布快照 JSON 字符串 */
    private String snapshotJson;

    /** 发布备注 */
    private String remark;

    /** 发布人用户 id */
    private Long publishedBy;

    /** 发布时间 */
    private LocalDateTime publishedAt;

    @TableLogic
    private Integer deleted;
}
