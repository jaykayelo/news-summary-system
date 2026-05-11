package com.summary.controller;

import com.summary.common.Result;
import com.summary.entity.Announcement;
import com.summary.service.AnnouncementService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 公告管理控制器（管理员）
 */
@RestController
@RequestMapping("/admin/announcements")
@Api(tags = "公告管理接口（管理员）")
public class AdminAnnouncementController {

    @Autowired
    private AnnouncementService announcementService;

    @GetMapping
    @ApiOperation("获取所有公告")
    public Result<List<Announcement>> getAll() {
        return Result.success(announcementService.getAll());
    }

    @PostMapping
    @ApiOperation("保存公告")
    public Result<?> save(@RequestBody Announcement announcement) {
        boolean ok = announcementService.save(announcement);
        return ok ? Result.success("保存成功") : Result.error("保存失败");
    }

    @DeleteMapping("/{id}")
    @ApiOperation("删除公告")
    public Result<?> delete(@PathVariable Long id) {
        boolean ok = announcementService.delete(id);
        return ok ? Result.success("删除成功") : Result.error("删除失败");
    }

    @PutMapping("/{id}/status")
    @ApiOperation("更新公告状态")
    public Result<?> updateStatus(@PathVariable Long id, @RequestParam Integer status) {
        boolean ok = announcementService.updateStatus(id, status);
        return ok ? Result.success("操作成功") : Result.error("操作失败");
    }
}
