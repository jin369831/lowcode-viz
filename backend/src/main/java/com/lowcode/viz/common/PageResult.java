package com.lowcode.viz.common;

import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 统一分页响应结构。
 * <p>契约字段：records / total / pageNum / pageSize。</p>
 *
 * @param <T> 列表元素类型
 */
@Getter
@Setter
public class PageResult<T> {

    /** 当前页数据 */
    private List<T> records;

    /** 总记录数 */
    private long total;

    /** 当前页码，从 1 开始 */
    private long pageNum;

    /** 每页条数 */
    private long pageSize;

    public PageResult() {
    }

    public PageResult(List<T> records, long total, long pageNum, long pageSize) {
        this.records = records;
        this.total = total;
        this.pageNum = pageNum;
        this.pageSize = pageSize;
    }

    /** 由 MyBatis-Plus 分页结果构建（VO 已转换完成） */
    public static <T> PageResult<T> of(IPage<?> page, List<T> records) {
        return new PageResult<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * P0 五期契约使用 list 作为列表字段（历史契约与前端类型使用 records）。
     * <p>同时序列化 list 与 records，兼容两版契约。</p>
     */
    public List<T> getList() {
        return records;
    }

    /** 空分页结果 */
    public static <T> PageResult<T> empty(long pageNum, long pageSize) {
        return new PageResult<>(List.of(), 0L, pageNum, pageSize);
    }
}
