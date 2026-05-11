package com.summary.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.summary.entity.AdminApply;
import org.apache.ibatis.annotations.Mapper;

/**
 * 管理员注册申请Mapper接口
 */
@Mapper
public interface AdminApplyMapper extends BaseMapper<AdminApply> {
}
