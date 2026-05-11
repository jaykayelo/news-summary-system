package com.summary.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.summary.entity.AdminApply;
import com.baomidou.mybatisplus.core.metadata.IPage;

/**
 * 管理员注册申请Service接口
 */
public interface AdminApplyService extends IService<AdminApply> {

    /**
     * 提交管理员注册申请
     */
    Long apply(AdminApply adminApply);

    /**
     * 审核申请（通过/拒绝）
     */
    void review(Long id, Integer status, Long reviewerId, String reviewNote);

    /**
     * 分页查询
     */
    IPage<AdminApply> getPage(Integer pageNum, Integer pageSize, String keyword, Integer status);
}
