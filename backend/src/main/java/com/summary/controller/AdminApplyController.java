package com.summary.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.summary.common.Result;
import com.summary.entity.AdminApply;
import com.summary.service.AdminApplyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * 管理员注册申请Controller
 */
@RestController
@RequestMapping("/admin-apply")
public class AdminApplyController {

    @Autowired
    private AdminApplyService adminApplyService;

    /**
     * 提交管理员注册申请
     * POST /api/admin-apply/apply
     */
    @PostMapping("/apply")
    public Result<?> apply(@RequestBody AdminApply adminApply) {
        try {
            Long id = adminApplyService.apply(adminApply);
            return Result.success("管理员申请已提交，请等待审核", id);
        } catch (RuntimeException e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 审核申请（通过/拒绝）
     * PUT /api/admin-apply/review/{id}
     */
    @PutMapping("/review/{id}")
    public Result<?> review(@PathVariable Long id,
                            @RequestParam Integer status,
                            @RequestParam(required = false) Long reviewerId,
                            @RequestParam(required = false) String reviewNote) {
        try {
            adminApplyService.review(id, status, reviewerId, reviewNote);
            String msg = status == 1 ? "审核通过，已自动创建管理员账号" : "已拒绝该申请";
            return Result.success(null, msg);
        } catch (RuntimeException e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 分页查询申请列表
     * GET /api/admin-apply/page
     */
    @GetMapping("/page")
    public Result<?> page(@RequestParam(defaultValue = "1") Integer pageNum,
                          @RequestParam(defaultValue = "10") Integer pageSize,
                          @RequestParam(required = false) String keyword,
                          @RequestParam(required = false) Integer status) {
        IPage<AdminApply> page = adminApplyService.getPage(pageNum, pageSize, keyword, status);
        return Result.success(page);
    }

    /**
     * 获取申请详情
     * GET /api/admin-apply/{id}
     */
    @GetMapping("/{id}")
    public Result<?> detail(@PathVariable Long id) {
        AdminApply apply = adminApplyService.getById(id);
        if (apply == null) {
            return Result.error("记录不存在");
        }
        // 密码不返回前端
        apply.setPassword(null);
        return Result.success(apply);
    }

    /**
     * 删除申请记录
     * DELETE /api/admin-apply/{id}
     */
    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable Long id) {
        adminApplyService.removeById(id);
        return Result.success(null, "删除成功");
    }
}
