package com.summary.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.summary.entity.BannedWord;
import org.apache.ibatis.annotations.Mapper;

/**
 * 违禁词 Mapper 接口
 *
 * <p>使用 MyBatis-Plus 通用 CRUD
 * 分页查询通过 Service 层构建 LambdaQueryWrapper 调用 baseMapper.selectPage() 实现
 */
@Mapper
public interface BannedWordMapper extends BaseMapper<BannedWord> {
    // 无需自定义方法，使用 MyBatis-Plus 内置的 selectPage 即可
}
