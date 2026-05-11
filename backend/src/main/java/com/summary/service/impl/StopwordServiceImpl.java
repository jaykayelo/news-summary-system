package com.summary.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.summary.dto.PageRequest;
import com.summary.entity.Stopword;
import com.summary.mapper.StopwordMapper;
import com.summary.service.SummaryService;
import com.summary.service.StopwordService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class StopwordServiceImpl implements StopwordService {

    @Autowired
    private StopwordMapper stopwordMapper;

    @Override
    public SummaryService.PageResult<Stopword> getPage(PageRequest request) {
        Page<Stopword> page = new Page<>(request.getPageNum(), request.getPageSize());
        LambdaQueryWrapper<Stopword> wrapper = new LambdaQueryWrapper<Stopword>()
                .orderByAsc(Stopword::getId);
        if (request.getKeyword() != null && !request.getKeyword().isEmpty()) {
            wrapper.like(Stopword::getWord, request.getKeyword());
        }
        Page<Stopword> result = stopwordMapper.selectPage(page, wrapper);
        return new SummaryService.PageResult<>(result.getRecords(), result.getTotal(),
                (int) result.getCurrent(), (int) result.getSize());
    }

    @Override
    public List<Stopword> search(String keyword) {
        return stopwordMapper.selectList(
                new LambdaQueryWrapper<Stopword>()
                        .like(Stopword::getWord, keyword)
                        .orderByAsc(Stopword::getId)
                        .last("LIMIT 50")
        );
    }

    @Override
    public boolean add(Stopword stopword) {
        // 检查是否已存在
        Long count = stopwordMapper.selectCount(
                new LambdaQueryWrapper<Stopword>().eq(Stopword::getWord, stopword.getWord())
        );
        if (count > 0) throw new RuntimeException("停用词已存在: " + stopword.getWord());
        stopword.setStatus(0);
        stopword.setSource(1); // 用户自定义
        return stopwordMapper.insert(stopword) > 0;
    }

    @Override
    public int batchImport(List<String> words) {
        int count = 0;
        for (String word : words) {
            try {
                Stopword sw = new Stopword();
                sw.setWord(word.trim());
                sw.setStatus(0);
                sw.setSource(1);
                stopwordMapper.insert(sw);
                count++;
            } catch (Exception ignored) {
                // 跳过重复的
            }
        }
        return count;
    }

    @Override
    public boolean delete(Long id) {
        return stopwordMapper.deleteById(id) > 0;
    }

    @Override
    public List<String> getAllEnabledWords() {
        List<Stopword> list = stopwordMapper.selectList(
                new LambdaQueryWrapper<Stopword>().eq(Stopword::getStatus, 0)
        );
        return list.stream().map(Stopword::getWord).collect(Collectors.toList());
    }
}
