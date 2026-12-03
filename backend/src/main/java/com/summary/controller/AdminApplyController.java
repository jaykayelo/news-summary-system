package com.summary.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.summary.common.AuthContext;
import com.summary.common.NotFoundException;
import com.summary.common.Result;
import com.summary.dto.RegisterDTO;
import com.summary.entity.AdminApply;
import com.summary.service.AdminApplyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;

/**
 * 管理员申请
 *
 * <ul>
 *   <li>POST /admin-apply/apply        提交申请（白名单，注册页使用）</li>
 *   <li>GET  /admin-apply/page         申请列表（管理员）</li>
 *   <li>PUT  /admin-apply/review/{id}  审核（管理员；审核人取自 Token）</li>
 *   <li>GET/DELETE /admin-apply/{id}   详情 / 删除（管理员）</li>
 * </ul>
 */
@RestController
@RequestMapping("/admin-apply")
public class AdminApplyController {

    @Autowired
    private AdminApplyService adminApplyService;

    @PostMapping("/apply")
    public Result<Long> apply(@Validated @RequestBody RegisterDTO dto) {
        return Result.success("管理员申请已提交，请等待审核", adminApplyService.apply(dto));
    }

    @PutMapping("/review/{id}")
    public Result<?> review(@PathVariable Long id,
                            @RequestParam Integer status,
                            @RequestParam(required = false) String reviewNote,
                            HttpServletRequest request) {
        adminApplyService.review(id, status, AuthContext.userId(request), reviewNote);
        return Result.success(status == 1 ? "审核通过，已自动创建管理员账号" : "已拒绝该申请", null);
    }

    @GetMapping("/page")
    public Result<IPage<AdminApply>> page(@RequestParam(defaultValue = "1") Integer pageNum,
                                          @RequestParam(defaultValue = "10") Integer pageSize,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) Integer status) {
        return Result.success(adminApplyService.getPage(pageNum, pageSize, keyword, status));
    }

    @GetMapping("/{id}")
    public Result<AdminApply> detail(@PathVariable Long id) {
        AdminApply apply = adminApplyService.getById(id);
        if (apply == null) throw new NotFoundException("记录不存在");
        return Result.success(apply);
    }

    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable Long id) {
        adminApplyService.removeById(id);
        return Result.success("删除成功", null);
    }
}
