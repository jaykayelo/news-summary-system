package com.summary.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.summary.common.JwtUtil;
import com.summary.dto.LoginRequest;
import com.summary.dto.RegisterDTO;
import com.summary.entity.AdminApply;
import com.summary.entity.SummaryRecord;
import com.summary.entity.User;
import com.summary.mapper.AdminApplyMapper;
import com.summary.mapper.SummaryRecordMapper;
import com.summary.mapper.UserMapper;
import com.summary.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 用户服务实现（论文§5.1.1）
 */
@Service
public class UserServiceImpl implements UserService {

    private static final Pattern PHONE = Pattern.compile("^1[3-9]\\d{9}$");
    private static final Pattern EMAIL = Pattern.compile("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$");

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private AdminApplyMapper adminApplyMapper;

    @Autowired
    private SummaryRecordMapper summaryRecordMapper;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    @Override
    public String login(LoginRequest request) {
        User user = getByUsername(request.getUsername());
        if (user == null) {
            // 用户表里没有，但可能是还没审核的管理员申请，给出明确提示
            AdminApply apply = adminApplyMapper.selectOne(new LambdaQueryWrapper<AdminApply>()
                    .eq(AdminApply::getUsername, request.getUsername()));
            if (apply != null && apply.getStatus() != null && apply.getStatus() == 0) {
                throw new RuntimeException("管理员申请正在审核中，审核通过后即可登录");
            }
            if (apply != null && apply.getStatus() != null && apply.getStatus() == 2) {
                String note = apply.getReviewNote() == null || apply.getReviewNote().isEmpty() ? "" : "（" + apply.getReviewNote() + "）";
                throw new RuntimeException("管理员申请未通过" + note + "，可修改后重新申请");
            }
            // 用户不存在与密码错误统一提示，避免被枚举用户名
            throw new RuntimeException("用户名或密码错误");
        }
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new RuntimeException("用户名或密码错误");
        }
        if (user.getStatus() != null && user.getStatus() == 1) {
            throw new RuntimeException("账号已被禁用，请联系管理员");
        }
        String role = user.getRole() != null && user.getRole() == 1 ? "ADMIN" : "USER";
        return JwtUtil.generateToken(user.getId(), user.getUsername(), role);
    }

    @Override
    public Long register(RegisterDTO dto) {
        if (getByUsername(dto.getUsername()) != null) {
            throw new RuntimeException("用户名已存在");
        }
        AdminApply pending = adminApplyMapper.selectOne(new LambdaQueryWrapper<AdminApply>()
                .eq(AdminApply::getUsername, dto.getUsername())
                .eq(AdminApply::getStatus, 0));
        if (pending != null) {
            throw new RuntimeException("该用户名有待审核的管理员申请");
        }
        User user = new User();
        user.setUsername(dto.getUsername());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setRealName(dto.getRealName() == null || dto.getRealName().isEmpty() ? dto.getUsername() : dto.getRealName());
        user.setEmail(dto.getEmail());
        user.setRole(0);   // 注册一律普通用户
        user.setStatus(0);
        userMapper.insert(user);
        return user.getId();
    }

    @Override
    public User getById(Long id) {
        return userMapper.selectById(id);
    }

    @Override
    public User getByUsername(String username) {
        return userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
    }

    @Override
    public void updatePassword(Long userId, String oldPassword, String newPassword) {
        if (oldPassword == null || oldPassword.isEmpty() || newPassword == null || newPassword.isEmpty()) {
            throw new IllegalArgumentException("密码不能为空");
        }
        if (newPassword.length() < 6 || newPassword.length() > 32) {
            throw new IllegalArgumentException("新密码长度为6-32位");
        }
        User user = userMapper.selectById(userId);
        if (user == null) throw new RuntimeException("用户不存在");
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new IllegalArgumentException("原密码错误");
        }
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new IllegalArgumentException("新密码不能与原密码相同");
        }
        User upd = new User();
        upd.setId(userId);
        upd.setPassword(passwordEncoder.encode(newPassword));
        userMapper.updateById(upd);
    }

    @Override
    public Map<String, Object> profile(Long userId) {
        User u = userMapper.selectById(userId);
        if (u == null) throw new RuntimeException("用户不存在");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", u.getId());
        m.put("username", u.getUsername());
        m.put("realName", u.getRealName());
        m.put("nickname", u.getNickname() == null || u.getNickname().isEmpty() ? u.getUsername() : u.getNickname());
        m.put("email", u.getEmail());
        m.put("phone", u.getPhone());
        m.put("avatarUrl", u.getAvatarUrl());
        m.put("role", u.getRole() != null && u.getRole() == 1 ? "admin" : "user");
        m.put("createTime", u.getCreateTime());
        Long count = summaryRecordMapper.selectCount(new LambdaQueryWrapper<SummaryRecord>()
                .eq(SummaryRecord::getUserId, userId));
        m.put("summaryCount", count == null ? 0 : count);
        return m;
    }

    @Override
    public Map<String, Object> updateProfile(Long userId, Map<String, String> body) {
        User upd = new User();
        upd.setId(userId);
        if (body.containsKey("nickname")) {
            String v = trim(body.get("nickname"));
            if (v.length() > 30) throw new IllegalArgumentException("昵称不能超过30字");
            upd.setNickname(v);
        }
        if (body.containsKey("realName")) {
            String v = trim(body.get("realName"));
            if (v.length() > 50) throw new IllegalArgumentException("姓名不能超过50字");
            upd.setRealName(v);
        }
        if (body.containsKey("phone")) {
            String v = trim(body.get("phone"));
            if (!v.isEmpty() && !PHONE.matcher(v).matches()) throw new IllegalArgumentException("手机号格式不正确");
            upd.setPhone(v);
        }
        if (body.containsKey("email")) {
            String v = trim(body.get("email"));
            if (!v.isEmpty() && !EMAIL.matcher(v).matches()) throw new IllegalArgumentException("邮箱格式不正确");
            upd.setEmail(v);
        }
        if (body.containsKey("avatarUrl")) {
            String v = trim(body.get("avatarUrl"));
            if (!v.isEmpty() && !(v.startsWith("https://") || v.startsWith("http://") || v.startsWith("data:image/"))) {
                throw new IllegalArgumentException("头像地址不合法");
            }
            if (v.length() > 200_000) throw new IllegalArgumentException("头像图片过大");
            upd.setAvatarUrl(v);
        }
        userMapper.updateById(upd);
        return profile(userId);
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
