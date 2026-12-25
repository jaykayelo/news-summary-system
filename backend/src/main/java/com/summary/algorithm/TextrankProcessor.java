package com.summary.algorithm;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * TextRank算法处理器：Java 后端与 Python 算法模块之间的桥梁（论文§4.4、§5.4）
 *
 * <p>以子进程方式运行 {@code textrank_algorithm.py --stdin-json}，参数通过标准输入传 JSON，
 * 避免旧版命令行引号转义只在 Windows 上能用的问题。
 *
 * <p>失败时抛出 {@link AlgorithmException}，由上层返回错误给用户；
 * 不再悄悄降级成「首尾句」冒充算法结果。
 */
@Component
public class TextrankProcessor {

    private static final Logger logger = LoggerFactory.getLogger(TextrankProcessor.class);

    /** Python 解释器（Linux 一般是 python3），可用环境变量 PYTHON_CMD 覆盖 */
    @Value("${textrank.python-command:python3}")
    private String pythonCommand;

    /** 算法脚本路径（相对后端工作目录或绝对路径） */
    @Value("${textrank.script-path:algorithm/textrank_algorithm.py}")
    private String scriptPath;

    @Value("${textrank.timeout-seconds:30}")
    private long timeoutSeconds;

    /**
     * 执行改进 TextRank，返回算法原始输出（snake_case 字段，含 sentences / keywords / similarity_matrix）
     */
    public Map<String, Object> process(Map<String, Object> params) {
        File script = new File(scriptPath);
        if (!script.isFile()) {
            throw new AlgorithmException("找不到算法脚本：" + scriptPath);
        }
        String input = JSON.toJSONString(params);
        Process process;
        try {
            ProcessBuilder pb = new ProcessBuilder(pythonCommand, script.getPath(), "--stdin-json");
            pb.redirectErrorStream(false);
            process = pb.start();
        } catch (Exception e) {
            throw new AlgorithmException("无法启动 Python（" + pythonCommand + "）：" + e.getMessage(), e);
        }

        try {
            try (OutputStream os = process.getOutputStream()) {
                os.write(input.getBytes(StandardCharsets.UTF_8));
            }
            // 并发读取 stdout/stderr，防止缓冲区写满卡死
            StreamCollector out = new StreamCollector(process.getInputStream());
            StreamCollector err = new StreamCollector(process.getErrorStream());
            out.start();
            err.start();
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new AlgorithmException("算法执行超时（" + timeoutSeconds + " 秒）");
            }
            out.join(2000);
            err.join(2000);
            String stdout = out.text().trim();
            int exit = process.exitValue();

            JSONObject root = parse(stdout);
            if (root != null && root.containsKey("error")) {
                throw new AlgorithmException(String.valueOf(root.get("error")));
            }
            if (exit != 0 || root == null) {
                String tail = err.text();
                tail = tail.length() > 300 ? tail.substring(tail.length() - 300) : tail;
                logger.error("[TextRank] 退出码 {}，stderr: {}", exit, tail);
                throw new AlgorithmException("Python 脚本执行失败（退出码 " + exit + "）");
            }
            if (root.getString("summary_text") == null) {
                throw new AlgorithmException("算法输出缺少 summary_text");
            }
            return root;
        } catch (AlgorithmException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AlgorithmException("算法执行被中断", e);
        } catch (Exception e) {
            throw new AlgorithmException("算法调用异常：" + e.getMessage(), e);
        }
    }

    /** 脚本可能在 JSON 前打印 jieba 的加载提示，取第一个 { 到最后一个 } */
    static JSONObject parse(String stdout) {
        int start = stdout.indexOf('{');
        int end = stdout.lastIndexOf('}');
        if (start < 0 || end <= start) return null;
        try {
            return JSON.parseObject(stdout.substring(start, end + 1));
        } catch (Exception e) {
            return null;
        }
    }

    private static class StreamCollector extends Thread {
        private final InputStream in;
        private final ByteArrayOutputStream buf = new ByteArrayOutputStream();
        StreamCollector(InputStream in) { this.in = in; setDaemon(true); }
        @Override public void run() {
            try { in.transferTo(buf); } catch (Exception ignored) { }
        }
        String text() { return buf.toString(StandardCharsets.UTF_8); }
    }
}
