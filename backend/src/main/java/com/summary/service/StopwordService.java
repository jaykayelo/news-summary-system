package com.summary.service;

import com.summary.dto.PageRequest;
import com.summary.entity.Stopword;

import java.util.List;

/**
 * 停用词管理服务接口
 * <p>对应论文§5.2.4节：停用词管理功能
 */
public interface StopwordService {

    /** 分页查询停用词 */
    SummaryService.PageResult<Stopword> getPage(PageRequest request);

    /** 搜索停用词 */
    List<Stopword> search(String keyword);

    /** 添加停用词 */
    boolean add(Stopword stopword);

    /** 批量导入停用词 */
    int batchImport(List<String> words);

    /** 删除停用词 */
    boolean delete(Long id);

    /** 获取所有启用的停用词（供算法使用） */
    List<String> getAllEnabledWords();
}
