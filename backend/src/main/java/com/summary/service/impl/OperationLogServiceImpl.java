package com.summary.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.summary.entity.OperationLog;
import com.summary.mapper.OperationLogMapper;
import com.summary.service.OperationLogService;
import org.springframework.stereotype.Service;

@Service
public class OperationLogServiceImpl extends ServiceImpl<OperationLogMapper, OperationLog> implements OperationLogService {

    @Override
    public void log(Long operatorId, String operatorName, String action, String description, String ipAddress) {
        OperationLog operationLog = new OperationLog();
        operationLog.setOperatorId(operatorId);
        operationLog.setOperatorName(operatorName);
        operationLog.setAction(action);
        operationLog.setDescription(description);
        operationLog.setIpAddress(ipAddress);
        this.save(operationLog);
    }
}
