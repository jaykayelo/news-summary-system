package com.summary.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.summary.entity.OperationLog;

public interface OperationLogService extends IService<OperationLog> {

    /**
     * 记录操作日志
     */
    void log(Long operatorId, String operatorName, String action, String description, String ipAddress);
}
