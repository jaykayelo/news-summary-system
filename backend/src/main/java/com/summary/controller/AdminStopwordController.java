package com.summary.controller;

import com.summary.common.Result;
import com.summary.dto.PageRequest;
import com.summary.entity.Stopword;
import com.summary.service.SummaryService;
import com.summary.service.StopwordService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 停用词管理控制器（管理员）
 *
 * <p>对应论文§5.2.4节：停用词管理功能
 */
@RestController
@RequestMapping("/admin/stopwords")
@Api(tags = "停用词管理接口（管理员）")
public class AdminStopwordController {

    @Autowired
    private StopwordService stopwordService;

    /** 分页查询 */
    @GetMapping
    @ApiOperation("分页查询停用词")
    public Result<SummaryService.PageResult<Stopword>> getPage(PageRequest request) {
        return Result.success(stopwordService.getPage(request));
    }

    /** 搜索停用词 */
    @GetMapping("/search")
    @ApiOperation("搜索停用词")
    public Result<List<Stopword>> search(@RequestParam String keyword) {
        return Result.success(stopwordService.search(keyword));
    }

    /** 添加停用词 */
    @PostMapping
    @ApiOperation("添加停用词")
    public Result<?> add(@RequestBody Stopword stopword) {
        boolean ok = stopwordService.add(stopword);
        return ok ? Result.success("添加成功") : Result.error("添加失败");
    }

    /** 批量导入 */
    @PostMapping("/batch")
    @ApiOperation("批量导入停用词")
    public Result<Integer> batchImport(@RequestBody List<String> words) {
        int count = stopwordService.batchImport(words);
        return Result.success("成功导入" + count + "条", count);
    }

    /** 删除 */
    @DeleteMapping("/{id}")
    @ApiOperation("删除停用词")
    public Result<?> delete(@PathVariable Long id) {
        boolean ok = stopwordService.delete(id);
        return ok ? Result.success("删除成功") : Result.error("删除失败");
    }
}
