package com.summary.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.summary.dto.RegisterDTO;
import com.summary.entity.AdminApply;
import com.summary.entity.User;
import com.summary.mapper.AdminApplyMapper;
import com.summary.mapper.UserMapper;
import com.summary.service.AdminApplyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class AdminApplyServiceImpl extends ServiceImpl<AdminApplyMapper, AdminApply> implements AdminApplyService {

    @Autowired
    private AdminApplyMapper adminApplyMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Override
    public Long apply(RegisterDTO dto) {
        if (userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, dto.getUsername())) != null) {
            throw new RuntimeException("该用户名已被注册");
        }
        if (dto.getReason() == null || dto.getReason().trim().length() < 5) {
            throw new IllegalArgumentException("请填写申请理由（至少5个字）");
        }
        AdminApply exist = adminApplyMapper.selectOne(new LambdaQueryWrapper<AdminApply>()
                .eq(AdminApply::getUsername, dto.getUsername()));
        if (exist != null && exist.getStatus() != null && exist.getStatus() == 0) {
            throw new RuntimeException("您已提交过管理员申请，请等待审核");
        }

        AdminApply a = exist != null ? exist : new AdminApply();
        a.setUsername(dto.getUsername());
        a.setPassword(passwordEncoder.encode(dto.getPassword()));
        a.setRealName(dto.getRealName() == null || dto.getRealName().isEmpty() ? dto.getUsername() : dto.getRealName());
        a.setEmail(dto.getEmail());
        a.setReason(dto.getReason().trim());
        a.setStatus(0);
        a.setReviewerId(null);
        a.setReviewNote(null);
        a.setReviewTime(null);
        if (exist == null) {
            adminApplyMapper.insert(a);
        } else {
            // 被拒绝后重新申请（用户名唯一，复用原记录）
            a.setApplyTime(LocalDateTime.now());
            adminApplyMapper.updateById(a);
            adminApplyMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<AdminApply>()
                    .eq(AdminApply::getId, a.getId())
                    .set(AdminApply::getReviewerId, null)
                    .set(AdminApply::getReviewNote, null)
                    .set(AdminApply::getReviewTime, null));
        }
        return a.getId();
    }

    @Transactional
    @Override
    public void review(Long id, Integer status, Long reviewerId, String reviewNote) {
        if (status == null || (status != 1 && status != 2)) {
            throw new IllegalArgumentException("审核状态只能是 1（通过）或 2（拒绝）");
        }
        AdminApply apply = adminApplyMapper.selectById(id);
        if (apply == null) throw new RuntimeException("申请记录不存在");
        if (apply.getStatus() != null && apply.getStatus() != 0) {
            throw new RuntimeException("该申请已审核，请勿重复操作");
        }
        if (status == 1 && userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, apply.getUsername())) != null) {
            throw new RuntimeException("该用户名已被注册，无法通过");
        }

        apply.setStatus(status);
        apply.setReviewerId(reviewerId);
        apply.setReviewNote(reviewNote);
        apply.setReviewTime(LocalDateTime.now());
        adminApplyMapper.updateById(apply);

        if (status == 1) {
            User user = new User();
            user.setUsername(apply.getUsername());
            user.setPassword(apply.getPassword()); // 申请时已 BCrypt
            user.setRealName(apply.getRealName());
            user.setEmail(apply.getEmail());
            user.setRole(1);
            user.setStatus(0);
            userMapper.insert(user);
        }
    }

    @Override
    public IPage<AdminApply> getPage(Integer pageNum, Integer pageSize, String keyword, Integer status) {
        Page<AdminApply> page = new Page<>(pageNum, Math.min(Math.max(pageSize, 1), 100));
        LambdaQueryWrapper<AdminApply> w = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isEmpty()) {
            w.and(q -> q.like(AdminApply::getUsername, keyword)
                    .or().like(AdminApply::getEmail, keyword)
                    .or().like(AdminApply::getRealName, keyword));
        }
        if (status != null) w.eq(AdminApply::getStatus, status);
        w.orderByDesc(AdminApply::getApplyTime);
        return adminApplyMapper.selectPage(page, w);
    }
}
