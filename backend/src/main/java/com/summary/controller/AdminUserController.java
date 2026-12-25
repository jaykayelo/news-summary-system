package com.summary.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.summary.common.Result;
import com.summary.entity.User;
import com.summary.mapper.UserMapper;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * 用户管理控制器（管理员）
 *
 * <p>对应论文§5.2.1节：用户管理功能
 */
@RestController
@RequestMapping("/admin/users")
@Api(tags = "用户管理接口（管理员）")
public class AdminUserController {

    @Autowired
    private UserMapper userMapper;

    /** 分页查询用户 */
    @GetMapping
    @ApiOperation("分页查询用户")
    public Result<Page<User>> getPage(
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(required = false) String keyword) {

        Page<User> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<User>()
                .eq(User::getDeleted, 0)
                .orderByDesc(User::getCreateTime);

        if (keyword != null && !keyword.isEmpty()) {
            wrapper.and(w -> w.like(User::getUsername, keyword)
                            .or().like(User::getRealName, keyword));
        }

        return Result.success(userMapper.selectPage(page, wrapper));
    }

    /** 修改用户状态（启用/禁用） */
    @PutMapping("/{id}/status")
    @ApiOperation("修改用户状态")
    public Result<?> updateStatus(@PathVariable Long id, @RequestParam Integer status,
                                  javax.servlet.http.HttpServletRequest request) {
        if (status == null || (status != 0 && status != 1)) return Result.badRequest("状态只能是 0 或 1");
        if (id.equals(com.summary.common.AuthContext.userId(request))) return Result.badRequest("不能禁用自己的账号");
        User user = new User();
        user.setId(id);
        user.setStatus(status);
        return userMapper.updateById(user) > 0 ? Result.success() : Result.error("操作失败");
    }

    /** 删除用户 */
    @DeleteMapping("/{id}")
    @ApiOperation("删除用户")
    public Result<?> delete(@PathVariable Long id) {
        return userMapper.deleteById(id) > 0 ? Result.success("删除成功") : Result.error("删除失败");
    }
}
