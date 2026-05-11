package com.summary.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.summary.common.Result;
import com.summary.entity.BannedWord;
import com.summary.service.BannedWordService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

/**
 * 违禁词控制器
 */
@RestController
@RequestMapping("/banned-word")
public class BannedWordController {

    private final BannedWordService bannedWordService;

    public BannedWordController(BannedWordService bannedWordService) {
        this.bannedWordService = bannedWordService;
    }

    /**
     * 5. 批量导入违禁词
     *
     * @param words 违禁词列表
     * @return 导入数量
     */
    @PostMapping("/batch")
    @ApiOperation("批量导入违禁词（自动去重）")
    public Result<Integer> batchImport(@RequestBody List<String> words) {
        // 🌟 核心修改：调用 Service 的 count()，并强转为 int
        int beforeCount = (int) bannedWordService.count(); // 导入前数量
        bannedWordService.batchImport(words);
        int afterCount = (int) bannedWordService.count(); // 导入后数量
        return Result.success(afterCount - beforeCount); // 返回新增数量
    }

    /**
     * 检查文本中的违禁词
     *
     * @param body 包含 text 字段的请求体
     * @return 命中的违禁词列表（空列表表示安全）
     */
    @PostMapping("/check")
    @ApiOperation("检查文本是否包含违禁词")
    public Result<List<String>> checkText(@RequestBody Map<String, String> body) {
        String text = body.get("text");
        if (text == null || text.trim().isEmpty()) {
            return Result.error("待检查的文本不能为空");
        }
        List<String> found = bannedWordService.checkText(text);
        return Result.success(found);
    }

    /**
     * 分页查询违禁词列表
     */
    @GetMapping("/page")
    @ApiOperation("分页查询违禁词")
    public Result<IPage<BannedWord>> getPage(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword) {
        IPage<BannedWord> page = bannedWordService.getPage(pageNum, pageSize, keyword);
        return Result.success(page);
    }

    /**
     * 添加单个违禁词
     */
    @PostMapping
    @ApiOperation("添加违禁词")
    public Result<?> add(@RequestBody BannedWord bannedWord) {
        if (bannedWord.getWord() == null || bannedWord.getWord().trim().isEmpty()) {
            return Result.error("违禁词内容不能为空");
        }
        // 检查是否已存在
        long count = bannedWordService.count(new LambdaQueryWrapper<BannedWord>()
                .eq(BannedWord::getWord, bannedWord.getWord().trim()));
        if (count > 0) {
            return Result.error("该违禁词已存在");
        }
        bannedWord.setWord(bannedWord.getWord().trim());
        bannedWordService.save(bannedWord);
        return Result.success("添加成功");
    }

    /**
     * 删除违禁词
     */
    @DeleteMapping("/{id}")
    @ApiOperation("删除违禁词")
    public Result<?> delete(@PathVariable Integer id) {
        boolean success = bannedWordService.removeById(id);
        if (success) {
            return Result.success("删除成功");
        } else {
            return Result.error("删除失败，记录不存在");
        }
    }

    /**
     * 统计总数
     */
    @GetMapping("/count")
    @ApiOperation("统计违禁词总数")
    public Result<Long> count() {
        return Result.success(bannedWordService.count());
    }
}
