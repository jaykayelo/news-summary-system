package com.summary.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.summary.entity.Announcement;
import com.summary.mapper.AnnouncementMapper;
import com.summary.service.AnnouncementService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AnnouncementServiceImpl implements AnnouncementService {

    @Autowired
    private AnnouncementMapper announcementMapper;

    @Override
    public List<Announcement> getAllPublished() {
        return announcementMapper.selectList(
                new LambdaQueryWrapper<Announcement>()
                        .eq(Announcement::getStatus, 1)
                        .orderByDesc(Announcement::getCreateTime)
        );
    }

    @Override
    public List<Announcement> getAll() {
        return announcementMapper.selectList(
                new LambdaQueryWrapper<Announcement>().orderByDesc(Announcement::getCreateTime)
        );
    }

    @Override
    public boolean save(Announcement announcement) {
        if (announcement.getId() == null) {
            return announcementMapper.insert(announcement) > 0;
        } else {
            return announcementMapper.updateById(announcement) > 0;
        }
    }

    @Override
    public boolean delete(Long id) {
        return announcementMapper.deleteById(id) > 0;
    }

    @Override
    public boolean updateStatus(Long id, Integer status) {
        Announcement a = new Announcement();
        a.setId(id);
        a.setStatus(status);
        return announcementMapper.updateById(a) > 0;
    }
}
