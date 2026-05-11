package com.summary.service;

import com.summary.entity.Announcement;

import java.util.List;

/**
 * 公告管理服务接口
 */
public interface AnnouncementService {

    /** 获取所有已发布公告 */
    List<Announcement> getAllPublished();

    /** 获取所有公告（含草稿） */
    List<Announcement> getAll();

    /** 添加/编辑公告 */
    boolean save(Announcement announcement);

    /** 删除公告 */
    boolean delete(Long id);

    /** 发布/撤回公告 */
    boolean updateStatus(Long id, Integer status);
}
