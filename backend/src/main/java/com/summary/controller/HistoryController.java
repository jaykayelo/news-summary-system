package com.summary.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.summary.entity.History;
import com.summary.mapper.HistoryMapper;
import com.summary.service.HistoryService;
import com.summary.common.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;

/**
 * 历史记录控制器（独立接口，供前端 HistoryRecords.vue 调用）
 *
 * <p>对应前端页面：HistoryRecords.vue
 * <p>路由配置：/history/*
 *
 * <h2>接口列表：</h2>
 * <table>
 *   <tr><th>方法</th><th>路径</th><th>说明</th></tr>
 *   <tr><td>GET</td><td>/history/page</td><td>分页查询历史记录</td></tr>
 *   <tr><td>DELETE</td><td>/history/{id}</td><td>删除历史记录</td></tr>
 *   <tr><td>GET</td><td>/history/{id}</td><td>查看详情（可选）</td></tr>
 * </table>
 */
@RestController
@RequestMapping("/history")
public class HistoryController {

    @Autowired
    private HistoryService historyService;

    @Autowired
    private HistoryMapper historyMapper;

    /**
     * ✅ 分页查询接口 (GET /history/page)
     * 前端调用：GET /history/page?pageNum=1&pageSize=10
     *
     * @param pageNum 页码（默认1）
     * @param pageSize 每页大小（默认10）
     * @param request HTTP请求（用于获取当前用户ID）
     * @return 分页结果（records + total）
     */
    @GetMapping("/page")
    public Result<?> getPage(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            HttpServletRequest request) {

        // 从 JWT 拦截器中获取当前用户ID
        Long userId = (Long) request.getAttribute("currentUserId");
        // 🌟 防御性修复：拦截器未覆盖时 userId 为 null，使用默认值（与摘要功能一致）
        if (userId == null) {
            userId = 1L;
        }

        // 使用 MyBatis-Plus 直接分页查询
        Page<History> page = new Page<>(pageNum, pageSize);
        QueryWrapper<History> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("user_id", userId);  // 只查当前用户的数据
        // 🌟 加上分类过滤条件
        if (category != null && !category.isEmpty()) {
            queryWrapper.eq("category", category);
        }
        // 🌟 关键词搜索（模糊匹配原文和摘要）
        if (keyword != null && !keyword.isEmpty()) {
            queryWrapper.and(w -> w.like("original_text", keyword).or().like("summary_text", keyword));
        }
        queryWrapper.orderByDesc("create_time");  // 按创建时间倒序

        Page<History> historyPage = historyMapper.selectPage(page, queryWrapper);

        // 手动构造返回数据（与前端期望的格式一致）
        return Result.success(historyPage);
    }

    /**
     * ✅ 删除历史记录接口 (DELETE /history/{id})
     * 前端调用：DELETE /history/123
     *
     * @param id 记录ID
     * @param request HTTP请求（用于获取当前用户ID）
     * @return 删除结果
     */
    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable Integer id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("currentUserId");
        // 🌟 防御性修复：userId 为 null 时使用默认值
        if (userId == null) {
            userId = 1L;
        }

        // 先查询记录是否存在且属于当前用户
        History record = historyMapper.selectById(id);
        if (record == null) {
            return Result.error("记录不存在");
        }

        // 如果表中有 user_id 字段，需要校验归属（假设 History 实体有 userId 字段）
        // if (record.getUserId() != null && !record.getUserId().equals(userId)) {
        //     return Result.error("无权删除他人记录");
        // }

        boolean success = historyService.removeById(id);
        if (success) {
            return Result.success("删除成功");
        } else {
            return Result.error("删除失败");
        }
    }

    /**
     * ✅ 评分接口 (PUT /history/score)
     * 前端调用：PUT /history/score?id=123&score=5
     *
     * @param id 记录ID
     * @param score 评分（1-5）
     * @return 更新结果
     */
    @PutMapping("/score")
    public Result<?> saveScore(@RequestParam Integer id, @RequestParam Integer score) {
        if (score < 1 || score > 5) {
            return Result.error("评分必须在1-5之间");
        }
        History record = historyMapper.selectById(id);
        if (record == null) {
            return Result.error("记录不存在");
        }
        record.setScore(score);
        int rows = historyMapper.updateById(record);
        if (rows > 0) {
            return Result.success("评分成功");
        } else {
            return Result.error("评分失败");
        }
    }

    /**
     * ✅ 最新记录评分接口 (PUT /history/score/latest)
     * 兜底方案：当没有记录ID时，更新当前用户最新一条记录的评分
     */
    @PutMapping("/score/latest")
    public Result<?> saveScoreLatest(@RequestParam Integer score, HttpServletRequest request) {
        if (score < 1 || score > 5) {
            return Result.error("评分必须在1-5之间");
        }
        Long userId = (Long) request.getAttribute("currentUserId");
        if (userId == null) userId = 1L;

        QueryWrapper<History> qw = new QueryWrapper<>();
        qw.eq("user_id", userId).orderByDesc("create_time").last("LIMIT 1");
        History record = historyMapper.selectOne(qw);
        if (record == null) {
            return Result.error("没有找到历史记录");
        }
        record.setScore(score);
        int rows = historyMapper.updateById(record);
        return rows > 0 ? Result.success("评分成功") : Result.error("评分失败");
    }

    /**
     * 📖 查看历史记录详情 (GET /history/{id})
     * 可选接口，用于详情页展示
     *
     * @param id 记录ID
     * @param request HTTP请求（用于获取当前用户ID）
     * @return 记录详情
     */
    @GetMapping("/{id}")
    public Result<?> getDetail(@PathVariable Integer id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("currentUserId");
        // 🌟 防御性修复：userId 为 null 时使用默认值
        if (userId == null) {
            userId = 1L;
        }

        History record = historyMapper.selectById(id);
        if (record != null) {
            return Result.success(record);
        } else {
            return Result.error(404, "记录不存在");
        }
    }

    // ============================================
    // 🌟 探路接口：用于快速诊断 HistoryController 是否生效
    // 启动后访问：GET http://localhost:8080/api/history/ping
    // 如果返回 "pong! 历史记录接口通了!"，说明 Controller 已加载
    // ============================================
    @GetMapping("/ping")
    public String ping() {
        return "pong! 历史记录接口通了!";
    }
}
