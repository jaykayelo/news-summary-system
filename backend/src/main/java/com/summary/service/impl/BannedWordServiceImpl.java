package com.summary.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.summary.entity.BannedWord;
import com.summary.mapper.BannedWordMapper;
import com.summary.service.BannedWordService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 违禁词业务实现类
 */
@Service
public class BannedWordServiceImpl extends ServiceImpl<BannedWordMapper, BannedWord> implements BannedWordService {

    @Override
    public IPage<BannedWord> getPage(Integer pageNum, Integer pageSize, String keyword) {
        Page<BannedWord> page = new Page<>(pageNum, pageSize);

        LambdaQueryWrapper<BannedWord> wrapper = new LambdaQueryWrapper<>();

        // 如果有关键词，按 word 字段模糊查询
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.like(BannedWord::getWord, keyword.trim());
        }

        // 按创建时间倒序
        wrapper.orderByDesc(BannedWord::getCreateTime);

        // 使用 MyBatis-Plus 内置的 selectPage（无需自定义 mapper 方法）
        return baseMapper.selectPage(page, wrapper);
    }

    /**
     * 批量导入违禁词（自动去重）
     */
    @Override
    public void batchImport(List<String> words) {
        if (words == null || words.isEmpty()) return;

        for (String word : words) {
            word = word.trim();
            if (word.isEmpty()) continue;

            // 检查是否已存在（利用唯一索引 uk_word）
            long count = this.count(new LambdaQueryWrapper<BannedWord>()
                    .eq(BannedWord::getWord, word));
            if (count == 0) {
                BannedWord bw = new BannedWord();
                bw.setWord(word);
                this.save(bw);
            }
        }
    }

    @Override
    public long count() {
        return super.count();
    }

    /**
     * 检查文本中是否包含违禁词
     */
    @Override
    public List<String> checkText(String text) {
        List<String> found = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) return found;

        // 查询所有违禁词
        List<BannedWord> allWords = this.list(new LambdaQueryWrapper<>());

        for (BannedWord bw : allWords) {
            String word = bw.getWord();
            if (word != null && !word.trim().isEmpty() && text.contains(word)) {
                found.add(word);
            }
        }

        return found;
    }
}
