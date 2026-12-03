package com.summary.controller;

import com.summary.common.Result;
import com.summary.entity.Announcement;
import com.summary.service.AnnouncementService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 公告（公开，只返回已发布 status=1 的）——欢迎页、个人中心使用
 *
 * <p>前端旧代码调用的 /announcement/list 在后端并不存在，这里补上；
 * 草稿与撤回公告只能在 /admin/announcements 里看到。
 */
@RestController
@RequestMapping("/announcement")
public class AnnouncementController {

    @Autowired
    private AnnouncementService announcementService;

    @GetMapping("/list")
    public Result<List<Announcement>> list() {
        return Result.success(announcementService.getAllPublished());
    }
}
