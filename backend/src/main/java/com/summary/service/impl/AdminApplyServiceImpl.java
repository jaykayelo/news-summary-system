package com.summary.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.summary.entity.AdminApply;
import com.summary.entity.User;
import com.summary.mapper.AdminApplyMapper;
import com.summary.mapper.UserMapper;
import com.summary.service.AdminApplyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 管理员注册申请Service实现
 */
@Service
public class AdminApplyServiceImpl extends ServiceImpl<AdminApplyMapper, AdminApply> implements AdminApplyService {

    @Autowired
    private AdminApplyMapper adminApplyMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Override
    public Long apply(AdminApply adminApply) {
        // 检查用户名是否已被注册（t_user）
        User existUser = userMapper.selectOne(
            new LambdaQueryWrapper<User>().eq(User::getUsername, adminApply.getUsername())
        );
        if (existUser != null) {
            throw new RuntimeException("该用户名已被注册");
        }

        // 检查是否已有待审核的申请
        AdminApply existApply = adminApplyMapper.selectOne(
            new LambdaQueryWrapper<AdminApply>()
                .eq(AdminApply::getUsername, adminApply.getUsername())
                .eq(AdminApply::getStatus, 0)
        );
        if (existApply != null) {
            throw new RuntimeException("您已提交过管理员申请，请等待审核");
        }

        // 密码加密
        adminApply.setPassword(passwordEncoder.encode(adminApply.getPassword()));
        adminApply.setStatus(0); // 待审核

        adminApplyMapper.insert(adminApply);
        return adminApply.getId();
    }

    @Transactional
    @Override
    public void review(Long id, Integer status, Long reviewerId, String reviewNote) {
        AdminApply apply = adminApplyMapper.selectById(id);
        if (apply == null) {
            throw new RuntimeException("申请记录不存在");
        }
        if (apply.getStatus() != 0) {
            throw new RuntimeException("该申请已审核，请勿重复操作");
        }

        // 更新申请状态
        apply.setStatus(status);
        apply.setReviewerId(reviewerId);
        apply.setReviewNote(reviewNote);
        apply.setReviewTime(java.time.LocalDateTime.now());
        adminApplyMapper.updateById(apply);

        // 审核通过 → 自动创建管理员账号
        if (status == 1) {
            User user = new User();
            user.setUsername(apply.getUsername());
            user.setPassword(apply.getPassword()); // 已加密
            user.setRealName(apply.getRealName());
            user.setEmail(apply.getEmail());
            user.setRole(1); // 管理员
            user.setStatus(0); // 正常
            userMapper.insert(user);
        }
    }

    @Override
    public IPage<AdminApply> getPage(Integer pageNum, Integer pageSize, String keyword, Integer status) {
        Page<AdminApply> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<AdminApply> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isEmpty()) {
            wrapper.and(w -> w.like(AdminApply::getUsername, keyword)
                           .or().like(AdminApply::getEmail, keyword)
                           .or().like(AdminApply::getRealName, keyword));
        }
        if (status != null) {
            wrapper.eq(AdminApply::getStatus, status);
        }
        wrapper.orderByDesc(AdminApply::getApplyTime);
        return adminApplyMapper.selectPage(page, wrapper);
    }
}
