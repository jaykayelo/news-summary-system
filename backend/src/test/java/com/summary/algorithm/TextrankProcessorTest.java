package com.summary.algorithm;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.File;
import java.nio.file.Files;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 第2项：算法失败不再静默降级（用假脚本模拟 Python 输出） */
class TextrankProcessorTest {

    TextrankProcessor withScript(String body) throws Exception {
        File f = File.createTempFile("fake_textrank", ".py");
        f.deleteOnExit();
        Files.writeString(f.toPath(), body);
        TextrankProcessor p = new TextrankProcessor();
        ReflectionTestUtils.setField(p, "pythonCommand", "python3");
        ReflectionTestUtils.setField(p, "scriptPath", f.getAbsolutePath());
        ReflectionTestUtils.setField(p, "timeoutSeconds", 10L);
        return p;
    }

    @Test
    void readsParamsFromStdinAndParsesOutput() throws Exception {
        TextrankProcessor p = withScript("import sys,json\nd=json.loads(sys.stdin.read())\n"
                + "print('Building prefix dict...')\nprint(json.dumps({'summary_text': d['text'][:2], 'n': d['sentence_count']}))\n");
        Map<String, Object> r = p.process(Map.of("text", "引号\"和'空格 都没问题", "sentence_count", 3));
        assertThat(r.get("summary_text")).isEqualTo("引号");
        assertThat(r.get("n")).isEqualTo(3);
    }

    @Test
    void errorFieldBecomesException() throws Exception {
        TextrankProcessor p = withScript("import json,sys\nprint(json.dumps({'error':'输入文本不能为空'}))\nsys.exit(1)\n");
        assertThatThrownBy(() -> p.process(Map.of("text", ""))).isInstanceOf(AlgorithmException.class).hasMessage("输入文本不能为空");
    }

    @Test
    void crashBecomesException() throws Exception {
        TextrankProcessor p = withScript("raise RuntimeError('boom')\n");
        assertThatThrownBy(() -> p.process(Map.of("text", "x"))).isInstanceOf(AlgorithmException.class).hasMessageContaining("退出码");
    }

    @Test
    void missingScriptBecomesException() {
        TextrankProcessor p = new TextrankProcessor();
        ReflectionTestUtils.setField(p, "pythonCommand", "python3");
        ReflectionTestUtils.setField(p, "scriptPath", "/nonexistent/x.py");
        ReflectionTestUtils.setField(p, "timeoutSeconds", 5L);
        assertThatThrownBy(() -> p.process(Map.of())).isInstanceOf(AlgorithmException.class).hasMessageContaining("找不到算法脚本");
    }
}
