package com.summary.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.summary.dto.RegisterDTO;
import com.summary.entity.AdminApply;

/**
 * 管理员申请（注册页「管理员」→ 提交申请 → 管理员审核 → 通过后自动建号）
 */
public interface AdminApplyService extends IService<AdminApply> {

    /** 提交申请；被拒绝的用户名可以重新申请（复用原记录，状态重置为待审核） */
    Long apply(RegisterDTO dto);

    /** 审核：status 1=通过（创建管理员账号）2=拒绝；审核人取自当前登录管理员 */
    void review(Long id, Integer status, Long reviewerId, String reviewNote);

    IPage<AdminApply> getPage(Integer pageNum, Integer pageSize, String keyword, Integer status);
}
