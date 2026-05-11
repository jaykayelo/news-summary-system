package com.summary.service;

import com.summary.dto.SummaryRequestDTO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Service
public class AlgorithmInteractionService {

    @Autowired
    private RestTemplate restTemplate;

    @Value("${python.api.url:http://127.0.0.1:8000/api/summarize}")
    private String pythonApiUrl;

    /**
     * 调用 Python 微服务生成摘要
     *
     * @param requestDTO 前端传入的摘要请求参数
     * @return Python 服务返回的摘要结果（Map 结构，便于前端 ECharts 渲染）
     */
    public Map<String, Object> fetchSummaryFromPython(SummaryRequestDTO requestDTO) {
        try {
            // 发起 POST 请求，将结果直接映射为 Map，方便返回给前端进行 ECharts 渲染
            ResponseEntity<Map> response = restTemplate.postForEntity(pythonApiUrl, requestDTO, Map.class);
            return response.getBody();
        } catch (Exception e) {
            // 在实际项目中，这里应该抛出自定义的业务异常并记录日志
            throw new RuntimeException("调用算法微服务失败: " + e.getMessage());
        }
    }
}
