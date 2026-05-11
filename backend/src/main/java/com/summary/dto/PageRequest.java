package com.summary.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 分页请求DTO
 *
 * <p>通用分页参数，用于历史记录、停用词管理等列表查询
 * <p>对应论文§5.1.5节：历史记录分页功能
 */
@Data
public class PageRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 当前页码，默认第1页 */
    private Integer pageNum = 1;

    /** 每页条数，默认10条 */
    private Integer pageSize = 10;

    /** 搜索关键词（可选） */
    private String keyword;

    /** 排序字段 */
    private String sortField;

    /** 排序方向：asc/desc */
    private String sortOrder = "desc";

    /**
     * 获取MyBatis-Plus的offset值
     */
    public int getOffset() {
        return (pageNum - 1) * pageSize;
    }
}
