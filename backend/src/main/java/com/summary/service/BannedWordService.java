package com.summary.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.summary.entity.BannedWord;
import java.util.List;  // 🌟 补充缺失的 List 导入

/**
 * 违禁词业务接口
 */
public interface BannedWordService extends IService<BannedWord> {

    /**
     * 分页查询违禁词列表（支持关键词搜索）
     *
     * @param pageNum 页码
     * @param pageSize 每页大小
     * @param keyword 搜索关键词
     * @return 分页结果
     */
    IPage<BannedWord> getPage(Integer pageNum, Integer pageSize, String keyword);

    /**
     * 批量导入违禁词（自动去重）
     *
     * @param words 违禁词列表
     */
    void batchImport(List<String> words);

    /**
     * 统计违禁词总数
     *
     * @return 违禁词数量
     */
    long count();

    /**
     * 检查文本中是否包含违禁词
     *
     * @param text 待检查的文本
     * @return 命中的违禁词列表（空列表表示无违禁词）
     */
    List<String> checkText(String text);
}
